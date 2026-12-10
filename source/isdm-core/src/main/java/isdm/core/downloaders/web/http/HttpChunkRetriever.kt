// Copyright (C) 2026 Don PELY
// SPDX-License-Identifier: GPL-3.0-or-later

package isdm.core.downloaders.web.http

import isdm.core.CoreConfig
import isdm.core.downloaders.DownloadError
import isdm.core.network.http.HeaderMap
import isdm.core.network.http.HttpResponse
import isdm.core.network.http.Range
import isdm.core.network.http.isTlsVerificationError
import isdm.core.util.Logger
import isdm.core.util.PartRetry
import isdm.core.util.RetryDecision
import isdm.core.util.RetryPolicy
import isdm.core.util.Trouble
import isdm.core.util.isLinkExpiredStatus
import isdm.core.storage.PositionalOutput
import isdm.core.storage.RandomAccessOutput
import isdm.core.storage.at
import java.io.IOException
import kotlin.math.min


class HttpChunkRetriever(
    private val id: Long,
    private val context: HttpTaskContext,
    private val controller: ChunkController,
    private val config: CoreConfig
) {
    val buf: ByteArray

    init {
        Logger.info("$id Allocating buffer")
        buf = ByteArray(256 * 1024)
    }

    fun retrieveChunk() {
        try {
            retrieveChunkInternal()
        } catch (e: Throwable) {
            // Never let an unexpected exception or error (out of memory, stack overflow) kill the thread
            // with the chunk still Downloading, or the download hangs with no error.
            if (isCancelled()) return
            Logger.error("ISDM", "Chunk $id failed with unexpected error", e)
            chunkFailed(DownloadError.InternalError)
        } finally {
            // A return from inside the response's use{} skips clearing it there.
            context.chunks[id]?.response?.set(null)
        }
    }

    private fun retrieveChunkInternal() {
        var retryCount = 0
        var maxByteRange: Long? = null
        // How long to wait before the next attempt.
        var waitMs = 5000L
        // Busy servers and refusals while the download receives data: RetryPolicy's rules, not maxRetries.
        val partRetry = PartRetry(controller.clock, config.maxRetries)

        while (!isCancelled()) {
            // Check if already completed in case of resume
            if (isAlreadyDone()) return

            val data = getRequestData() ?: return
            Logger.info(data)
            val (startOffset, endOffset) = makeRange(data)
            Logger.info("start: $startOffset, end: $endOffset")
            val shouldRetry = when (val connectResult = connect(startOffset, endOffset)) {
                is ConnectResult.Connected -> {
                    // The cancel check must be inside use{}: a chunk that gets cancelled (or whose
                    // entry is gone because the download just finished) between connect() and here
                    // still owns an open response body, and returning without closing it leaks the
                    // connection ("A connection to ... was leaked" from OkHttp on the next GC).
                    connectResult.response.use { res ->
                        // A tail racer that finishes this chunk cancels it to free this thread from a stalled read.
                        context.chunks[id]?.response?.set(res)
                        if (isCancelled()) return
                        // Where the link led this time (a request through the link may have been
                        // redirected somewhere fresh): later requests go there.
                        res.finalUrl?.let { context.finalUrl = it }
                        // A Retry-After applies only to the attempt right after that response.
                        waitMs = 5000L
                        val len = res.contentLength ?: -1L
                        if (len > 0) maxByteRange = data.offset + len
                        Logger.info("ISDM", "Chunk connected $id")
                        // Ready (shown as Connecting) until now; one finished or failed meanwhile keeps its status.
                        context.chunks[id]?.status?.compareAndSet(ChunkStatus.Ready, ChunkStatus.Downloading)
                        controller.onChunkConnected(
                            id,
                            // The first answer of this session, not of the download: a resume reports the
                            // size and name it gets now (see [HttpTaskContext.initReported]).
                            if (!context.initReported.getAndSet(true)) ChunkConfirmedData(
                                resumeSupport = res.statusCode == 206,
                                contentLength = res.contentLength,
                                contentRangeTotal = res.contentRangeTotal,
                                finalUrl = res.finalUrl,
                                contentDisposition = res.contentDisposition,
                                contentType = res.contentType,
                                lastModifiedMillis = res.lastModifiedMillis,
                                isRedirect = res.isRedirected,
                                // Not the ETag: mirrors of the same file have their own ETags.
                                validator = res.getHeader("Last-Modified"),
                            ) else null
                        )
                        if (isCancelled()) return
                        if (!copyDataOrRetry(res, maxByteRange)) {
                            false
                        } else if ((context.chunks[id]?.downloaded?.get() ?: 0L) > data.downloaded) {
                            // The connection delivered data before failing (e.g. a read timeout on a
                            // slow link): keep going without using up retries.
                            retryCount = 0
                            partRetry.onData()
                            true
                        } else {
                            // Nothing received on this attempt, e.g. a server that stalls: count it.
                            retryCount += 1
                            onRetry(retryCount)
                        }
                    }.also { context.chunks[id]?.response?.compareAndSet(connectResult.response, null) }
                }

                ConnectResult.InvalidResponse -> {
                    Logger.info("ISDM", "Chunk $id failed during connect")
                    chunkFailed(DownloadError.InvalidResponse)
                    false
                }

                ConnectResult.LinkExpired -> when (controller.onLinkRefused(id)) {
                    // The download is still receiving data: a connection limit. Wait without using up retries.
                    Refusal.Wait -> {
                        waitMs = partRetry.backoff()
                        true
                    }
                    Refusal.Expired -> {
                        chunkFailed(DownloadError.LinkExpired)
                        false
                    }
                }

                is ConnectResult.ServerTrouble -> when (val d = partRetry.next(Trouble.Server, connectResult.retryAfterMs)) {
                    is RetryDecision.Wait -> {
                        Logger.info("ISDM", "Chunk $id: server busy, again in ${d.ms} ms")
                        waitMs = d.ms
                        true
                    }
                    is RetryDecision.GiveUp -> {
                        Logger.info("ISDM", "Chunk $id: server busy for too long, giving up")
                        chunkFailed(d.error)
                        false
                    }
                }

                ConnectResult.TlsError -> {
                    Logger.info("ISDM", "Chunk $id failed during connect - TLS certificate verification failed")
                    chunkFailed(DownloadError.TlsError)
                    false
                }

                ConnectResult.NoResume -> {
                    Logger.info("ISDM", "Chunk $id failed during connect due to no resume")
                    context.noRangeSupport = true
                    chunkFailed(DownloadError.ResumeNotSupported)
                    false
                }

                is ConnectResult.Retry -> {
                    if (isCancelled()) {
                        Logger.info("ISDM", "Chunk $id cancelled during retry")
                        false
                    } else {
                        retryCount += 1
                        waitMs = connectResult.delay * 1000
                        onRetry(retryCount)
                    }
                }
            }
            if (isCancelled() || !shouldRetry) return
            if (waitMs > 0) {
                controller.onChunkWait(id, System.currentTimeMillis() + waitMs)
                try {
                    sleepUnlessCancelled(waitMs)
                } finally {
                    controller.onChunkWait(id, 0)
                }
            }
        }
    }

    /** Sleeps in short steps so Pause is noticed without waiting out the whole retry delay. */
    private fun sleepUnlessCancelled(millis: Long) {
        val deadline = System.currentTimeMillis() + millis
        while (!isCancelled()) {
            val left = deadline - System.currentTimeMillis()
            if (left <= 0) return
            Thread.sleep(min(left, RETRY_SLEEP_STEP_MS))
        }
    }

    private fun connect(startRange: Long, endRange: Long?): ConnectResult {
        val requestUrl = context.finalUrl ?: context.url
        Logger.info("ISDM", "Chunk: $id - Connecting to url $requestUrl")
        val range = if (endRange != null) Range(startRange, endRange - 1) else Range(startRange)
        Logger.info(range)
        val headers = context.rangeHeaders(bounded = endRange != null)
        val response = context.httpClient.getResponse(requestUrl, headers, context.cookie, range)
        response.onSuccess { r ->
            val retryAfter = if (r.statusCode in 200..299) null else RetryPolicy.retryAfterMs(r.getHeader("Retry-After"))
            val authenticate = r.getHeader("WWW-Authenticate")
            // A refusal that says when to come back is a busy server, not a dead link, even on the first request.
            if (retryAfter != null && isLinkExpiredStatus(r.statusCode, authenticate)) {
                Logger.info("ISDM", "Chunk: $id - refused with ${r.statusCode} and Retry-After: server busy")
                r.close()
                return ConnectResult.ServerTrouble(retryAfter)
            }
            if (isLinkExpiredStatus(r.statusCode, authenticate)) {
                // The link redirected to a target that is now refused, as a short-lived signed URL is once
                // it expires: go back through the link, which redirects to a fresh one.
                if (requestUrl != context.url) {
                    Logger.info("ISDM", "Chunk: $id - redirect target refused with ${r.statusCode}, following the link again")
                    r.close()
                    if (context.finalUrl == requestUrl) context.finalUrl = null
                    return ConnectResult.Retry(0)
                }
                // The link worked before (bytes are on disk) and is now refused: it expired, or the server
                // refuses one connection more than it allows. The controller tells which.
                if (context.downloaded.get() > 0) {
                    Logger.info("ISDM", "Chunk: $id - link refused with ${r.statusCode} after partial download")
                    r.close()
                    return ConnectResult.LinkExpired
                }
            }
            if (r.statusCode !in 200..299 && RetryPolicy.classify(r.statusCode, authenticate, retryAfter != null) != Trouble.Server) {
                // 416 among them: the range does not exist, and asking again cannot change that.
                Logger.error("ISDM", "Invalid status code: ${r.statusCode}")
                r.close()
                return ConnectResult.InvalidResponse
            }
            if (r.statusCode == 200 || r.statusCode == 206) {
                // A 200 is the whole file from byte 0, not the bounded range asked for, so it must not
                // be written at this chunk's offset. Without a Content-Length the check below would miss it.
                if (endRange != null && r.statusCode == 200) {
                    Logger.info("ISDM", "Chunk: $id, server ignored the range request (200)")
                    r.close()
                    return ConnectResult.NoResume
                }
                r.contentLength?.let { contentLength ->
                    endRange?.let { end ->
                        if (contentLength != end - startRange) {
                            Logger.info(
                                "ISDM",
                                "Chunk: $id, Content length mismatch - expected ${end - startRange} got $contentLength"
                            )
                            r.close()
                            return ConnectResult.NoResume
                        }
                    }
                }
                // A 206 must be the part that was asked for: its Content-Range start has to
                // match the requested offset, and its end may not run past the requested
                // range or past the stated total. Trusting a lying start writes the wrong
                // bytes at this chunk's offset. (A shorter end is a partial answer; the
                // copy loops already retry the rest by range.)
                if (r.statusCode == 206) {
                    val rangeStart = r.contentRangeStart
                    val rangeEnd = r.contentRangeEnd
                    val rangeTotal = r.contentRangeTotal
                    val lying = (rangeStart != null && rangeStart != startRange) ||
                        (rangeEnd != null && rangeStart != null && rangeEnd < rangeStart) ||
                        (rangeEnd != null && endRange != null && rangeEnd >= endRange) ||
                        (rangeEnd != null && rangeTotal != null && rangeEnd >= rangeTotal)
                    if (lying) {
                        Logger.info(
                            "ISDM",
                            "Chunk: $id, Content-Range $rangeStart-$rangeEnd/$rangeTotal does not match the requested $startRange-${endRange?.minus(1)}"
                        )
                        r.close()
                        return ConnectResult.InvalidResponse
                    }
                }
                return ConnectResult.Connected(r)
            } else {
                r.close()
                return ConnectResult.ServerTrouble(retryAfter)
            }
        }
        response.onFailure { t ->
            Logger.error("ISDM", "Connect error", t)
            if (isTlsVerificationError(t)) return ConnectResult.TlsError
        }
        return ConnectResult.Retry(5)
    }

    private fun copyDataOrRetry(res: HttpResponse, maxByteRange: Long?): Boolean {
        //Return true if retry is needed else false
        val copyResult =
            if (res.contentLength != null && res.contentLength!! > 0) {
                copyDataWithLength(res, maxByteRange!!)
            } else {
                copyDataWithoutLength(res)
            }
        return when (copyResult) {
            CopyResult.Done -> {
                Logger.info("ISDM", "Chunk $id copy_data done")
                context.write {
                    context.chunks[id]?.apply {
                        // A tail racer may have finished it already, and reported that.
                        if (status.getAndSet(ChunkStatus.Finished) != ChunkStatus.Finished) controller.onChunkFinished(id)
                    }
                }
                false
            }

            CopyResult.Retry -> {
                // A retry re-requests from this chunk's next byte, which needs range support:
                // a 206, a known total, or a known chunk length. Without any of those (a
                // chunked 200 stream) a retry could only restart the file, so it is unsupported.
                val canResume = res.contentLength != null || res.statusCode == 206 || context.totalSize != null ||
                    (context.chunks[id]?.length?.get() ?: 0L) > 0L
                if (!canResume) {
                    chunkFailed(DownloadError.ResumeNotSupported)
                    false
                } else {
                    Logger.info("ISDM", "Retrying download for chunk $id from copy data")
                    true
                }
            }

            CopyResult.Cancel -> {
                Logger.info("ISDM", "Chunk $id cancelled during copy_data")
                false
            }

            CopyResult.DiskError -> {
                Logger.info("ISDM", "Chunk $id failed during copy_data - disk error")
                chunkFailed(DownloadError.DiskSpaceError)
                false
            }

            CopyResult.Eof -> {
                Logger.info("ISDM", "Chunk $id failed during copy_data - eof error")
                chunkFailed(DownloadError.InvalidResponse)
                false
            }
        }
    }

    private fun copyDataWithLength(response: HttpResponse, maxByteRange: Long): CopyResult {
        Logger.info("ISDM", "copyDataWithLength")
        if (isCancelled()) {
            Logger.info("Chunk cancelled: $id")
            return CopyResult.Cancel
        }
        var rem: Long = 0
        val fileHandle: RandomAccessOutput?

        try {
            fileHandle = openFileHandle() ?: run {
                Logger.info("Chunk cancelled fs: $id")
                return CopyResult.Cancel
            }
        } catch (ioError: IOException) {
            return CopyResult.DiskError
        }

        try {
            while (true) {
                if (isCancelled()) {
                    Logger.info("Chunk cancelled: $id")
                    return CopyResult.Cancel
                }
                context.read {
                    val chunk = context.chunks[id] ?: return CopyResult.Cancel
                    rem = chunk.length.get() - chunk.downloaded.get()
                }
                if (isCancelled()) {
                    Logger.info("Chunk cancelled: $id")
                    return CopyResult.Cancel
                }
                if (rem <= 0) {
                    if (!controller.takeOverChunk(id, maxByteRange)) {
                        Logger.info("ISDM", "No takeover, downloading complete for chunk $id")
                        return CopyResult.Done
                    } else {
                        Logger.info("ISDM", "Takeover done, length increased for chunk $id")
                        continue
                    }
                }
                val x = min(rem, FILL_BYTES.toLong()).toInt()
                if (x == 0) {
                    Logger.info("ISDM", "Downloading complete for chunk $id")
                    return CopyResult.Done
                }
                // OkHttp hands out at most 8 KB per read; gather up to FILL_BYTES so the file write,
                // the lock round trips and the progress update happen once per 64 KB, not per 8 KB.
                var read = 0
                var readError = false
                while (read < x) {
                    val n = try {
                        response.inputStream.read(buf, read, x - read)
                    } catch (ioError: IOException) {
                        readError = true
                        break
                    }
                    if (n == -1) break
                    read += n
                }

                if (isCancelled()) {
                    Logger.info("Chunk cancelled: $id")
                    return CopyResult.Cancel
                }

                if (read == 0) {
                    if (readError) {
                        Logger.info("ISDM", "Error reading data for chunk  $id")
                        return CopyResult.Retry
                    }
                    // A clean end of this response before the chunk is whole (a server may
                    // answer an unbounded request with one bounded part): the rest is still
                    // fetchable by range, so retry from the next byte instead of failing.
                    val incomplete = context.chunks[id]?.let {
                        it.length.get() > 0 && it.downloaded.get() < it.length.get()
                    } ?: false
                    if (incomplete) {
                        Logger.info("ISDM", "Response ended before chunk $id was complete; retrying the rest")
                        return CopyResult.Retry
                    }
                    Logger.info("ISDM", "Unexpected EOF   $id")
                    return CopyResult.Eof
                }

                try {
                    fileHandle!!.write(buf, 0, read)
                } catch (ioError: IOException) {
                    // Pause or a takeover closes the file under this chunk: that is a cancel, not a disk error.
                    if (isCancelled()) return CopyResult.Cancel
                    Logger.error("ISDM", "Error writing to file for chunk $id", ioError)
                    return CopyResult.DiskError
                }

                context.write {
                    val chunk = context.chunks[id] ?: return CopyResult.Cancel
                    // Finished by a tail racer after the cancel check above: those bytes are written (the same
                    // bytes it wrote) but already counted.
                    if (chunk.status.get().let { it == ChunkStatus.Finished || it == ChunkStatus.Cancelled }) {
                        return CopyResult.Cancel
                    }
                    chunk.downloaded.addAndGet(read.toLong())
                }

                controller.updateBytesDownloaded(id, read.toLong())
                if (readError) {
                    // The bytes before the error are written and counted, so the retry resumes after them.
                    Logger.info("ISDM", "Error reading data for chunk  $id")
                    return CopyResult.Retry
                }
            }
        } finally {
            closeFileHandle(fileHandle)
        }
    }

    private fun onRetry(retryCount: Int): Boolean {
        if (retryCount > config.maxRetries) {
            Logger.info("ISDM", "Max retries reached for chunk $id")
            chunkFailed(DownloadError.NetworkError)
            return false
        }
        Logger.info("ISDM", "Retry after sleep $id")
        return true
    }

    private fun copyDataWithoutLength(response: HttpResponse): CopyResult {
        if (isCancelled()) return CopyResult.Cancel
        val buf = ByteArray(256 * 1024)

        var fileHandle: RandomAccessOutput

        try {
            fileHandle = openFileHandle() ?: run { return CopyResult.Cancel }
        } catch (ioError: IOException) {
            return CopyResult.DiskError
        }

        try {
            while (true) {
                if (isCancelled()) {
                    Logger.info("ISDM", "Download cancelled $id")
                    return CopyResult.Cancel
                }
                // When this chunk's length is known, never read past it: a chunked answer
                // carries no length of its own, and bytes past the bound belong to no chunk
                // (counting them is what pushed progress over 100%). Reads stay within
                // FILL_BYTES for the same split-safety reason as copyDataWithLength.
                var remaining: Long? = null
                context.read {
                    val chunk = context.chunks[id] ?: return CopyResult.Cancel
                    val len = chunk.length.get()
                    remaining = if (len > 0) len - chunk.downloaded.get() else null
                }
                if (remaining == 0L) {
                    Logger.info("ISDM", "Chunk $id reached its expected length")
                    return CopyResult.Done
                }
                if (remaining != null && remaining < 0L) {
                    Logger.info("ISDM", "Chunk $id downloaded past its expected length")
                    return CopyResult.Eof
                }
                val rem = remaining
                val toRead = if (rem != null) min(rem, FILL_BYTES.toLong()).toInt() else buf.size
                val read: Int
                try {
                    read = response.inputStream.read(buf, 0, toRead)
                } catch (ioError: IOException) {
                    Logger.info("ISDM", "Error reading data for chunk  $id")
                    return CopyResult.Retry
                }

                if (isCancelled()) {
                    return CopyResult.Cancel
                }
                if (read == -1) {
                    // EOF ends an unknown-size stream; with a known length a short EOF is a
                    // truncated answer, and the rest can still be fetched by range.
                    val incomplete = context.chunks[id]?.let {
                        it.length.get() > 0 && it.downloaded.get() < it.length.get()
                    } ?: false
                    if (incomplete) {
                        Logger.info("ISDM", "Response ended before chunk $id was complete; retrying the rest")
                        return CopyResult.Retry
                    }
                    Logger.info("ISDM", "EOF reached $id")
                    return CopyResult.Done
                }

                try {
                    fileHandle.write(buf, 0, read)
                } catch (ioError: IOException) {
                    // Pause or a takeover closes the file under this chunk: that is a cancel, not a disk error.
                    if (isCancelled()) return CopyResult.Cancel
                    Logger.error("ISDM", "Error writing to file for chunk $id", ioError)
                    return CopyResult.DiskError
                }

                context.write {
                    val chunk = context.chunks[id] ?: return CopyResult.Cancel
                    if (chunk.status.get().let { it == ChunkStatus.Finished || it == ChunkStatus.Cancelled }) {
                        return CopyResult.Cancel
                    }
                    chunk.downloaded.addAndGet(read.toLong())
                }

                controller.updateBytesDownloaded(id, read.toLong())
            }
        } finally {
            closeFileHandle(fileHandle)
        }
    }

    private fun makeRange(data: RequestData): Pair<Long, Long?> {
        if (data.length <= 0) {
            Logger.info("ISDM", "No length for chunk, using offset only")
            return Pair(data.offset, null)
        }
        val startOffset = data.offset + data.downloaded
        val endOffset = data.offset + data.length // - data.downloaded
        return Pair(startOffset, endOffset)
    }

    private fun getRequestData(): RequestData? {
        context.read {
            context.chunks[id]?.let {
                return RequestData(
                    context.url,
                    it.offset,
                    it.downloaded.get(),
                    it.length.get(),
                    !context.init.get()
                )
            }
        }
        return null
    }

    /** Also true once the chunk is Finished by someone else: a tail racer got its bytes first. */
    private fun isCancelled(): Boolean {
        if (context.stopFlag.get()) {
            return true
        }
        context.read {
            context.chunks[id]?.run { return status.get().let { it == ChunkStatus.Cancelled || it == ChunkStatus.Finished } }
        }
        return true
    }

    /**
     * This chunk's view of the part file's shared write handle (see [HttpTaskContext.output]), at the
     * chunk's next byte. Null once the download stopped, completed or failed: the handle is closed for good.
     */
    private fun openFileHandle(): RandomAccessOutput? {
        context.write {
            val chunk = context.chunks[id] ?: return null
            if (context.stopFlag.get() || context.completed.get()) return null
            val output = context.output { context.openPartFile() } ?: return null
            return output.at(chunk.offset + chunk.downloaded.get()).also { chunk.fileHandle.set(it) }
        }
        return null
    }

    private fun closeFileHandle(fileHandle: RandomAccessOutput?) {
        try {
            fileHandle?.close()
        } catch (e: Exception) {//No op
        }
        context.write {
            context.chunks[id]?.fileHandle?.set(null)
        }
    }

    private fun chunkFailed(downloadError: DownloadError) {
        context.write {
            context.chunks[id]?.apply {
                status.set(ChunkStatus.Failed)
            }
        }
        controller.onChunkFailed(id, downloadError)
    }

    private fun isAlreadyDone(): Boolean {
        // Write lock, not read: onChunkFinished takes the write lock (reentrant for the holder, but
        // a read lock cannot be upgraded). Marking Finished and notifying under the same lock
        // mirrors the CopyResult.Done path, so only one thread can see every chunk finished.
        context.write {
            val chunk = context.chunks[id] ?: return true
            if (chunk.status.get() == ChunkStatus.Finished) return true
            val len = chunk.length.get()
            val downloaded = chunk.downloaded.get()
            if (context.init.get() && len > 0 && len - downloaded <= 0) {
                chunk.status.set(ChunkStatus.Finished)
                controller.onChunkFinished(id)
                return true
            }
        }
        return false
    }

    private companion object {
        const val RETRY_SLEEP_STEP_MS = 200L
        /**
         * Bytes gathered before each write. Must stay at most 128 KB: a split only happens with
         * 256 KB or more remaining and leaves the split chunk half, so a fill still in flight can
         * never run past the chunk's new end.
         */
        const val FILL_BYTES = 64 * 1024
    }
}

/**
 * Opens the part file for the download's shared write handle, creating it on the first start. While
 * [PartAllocation] fills it, the file starts empty and the handle holds back every write until it is filled.
 */
internal fun HttpTaskContext.openPartFile(): PositionalOutput {
    val file = partFile
    val size = totalSize
    val filling = allocation.active
    if (tempFileCreated.get()) {
        // A part file written before must still be there, at full size (while it is being filled, at least as
        // far as the data in it); recreating it would silently lose what it held. Failing here is a disk
        // error, and the download stops.
        val length = file.length()
        val damaged = length < 0 || when {
            size == null -> false
            filling -> length > size || length < writtenEnd()
            else -> length != size
        }
        if (damaged) throw IOException("Part file missing or damaged: $file")
    }
    val output = when {
        tempFileCreated.get() -> file.openPositional(create = false).also {
            if (size != null) Logger.info("ISDM", "Temp file created already")
        }
        filling -> file.openPositional(create = true).also {
            Logger.info("ISDM", "Temp file created empty, to be filled to $size")
        }
        // Sized without writing the gap (setLength may zero-fill): see NioFileOps.createSparse.
        size != null -> file.openPositional(create = true, length = size).also {
            Logger.info("ISDM", "Temp file created with size $size")
        }
        else -> file.openPositional(create = true)
    }
    tempFileCreated.set(true)
    return if (filling) allocation.Guarded(output) else output
}

/** Where the data written so far ends: the furthest any chunk got. */
internal fun HttpTaskContext.writtenEnd(): Long = chunks.values.maxOfOrNull { it.offset + it.downloaded.get() } ?: 0L

/**
 * The headers for a range request: only bytes of the version the download started with may be added, so a
 * [bounded] range carries If-Range, and if the file changed the server sends the whole new file (200),
 * which is refused.
 */
internal fun HttpTaskContext.rangeHeaders(bounded: Boolean): HeaderMap? =
    validator?.takeIf { bounded }?.let { validator ->
        headers.orEmpty().filterKeys { !it.equals("If-Range", ignoreCase = true) } + ("If-Range" to listOf(validator))
    } ?: headers
