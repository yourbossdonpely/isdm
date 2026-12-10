// Copyright (C) 2026 Don PELY
// SPDX-License-Identifier: GPL-3.0-or-later

package isdm.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import isdm.core.network.http.ContentRange

/**
 * Sites that do not say how big the file is. A chunked answer carries no `Content-Length`, which used
 * to leave the size unknown for the whole download: the percentage sat at 0 and the progress ring never
 * moved, while the byte count kept climbing. The size is now read from `Content-Range` when the server
 * ranges, so the percentage, ETA and bar work; when no header has it, the download still completes and
 * the UI shows an indeterminate state instead of a frozen 0%.
 */
class TestHttpUnknownSize : HttpDownloadTestBase() {

    @Test
    fun chunkedAnswerWithRanges_sizeComesFromContentRange() {
        val bytes = randomData(400_000, 41)
        server.register(
            "/chunked-range", Endpoint(bytes, plan = { ConnPlan(omitContentLength = true) })
        )
        val host = download(1, "/chunked-range", 4)
        awaitSuccess(host)
        assertChecksumMatches(host, bytes)
        assertTrue(
            host.seenSizes.any { it == bytes.size.toLong() },
            "the size should reach the record, saw ${host.seenSizes.distinct()}"
        )
        assertTrue(
            host.seenProgress.any { it in 1..99 },
            "the percentage should move during the download, saw ${host.seenProgress}"
        )
    }

    /**
     * A server may answer the first unbounded request with a bounded part: Content-Length
     * is then only that part's length, while Content-Range states the whole file. Taking
     * the part length as the total understates the file and sends progress past 100%.
     */
    @Test
    fun boundedFirstResponse_totalComesFromContentRange() {
        val bytes = randomData(400_000, 43)
        server.register(
            "/bounded-first", Endpoint(bytes, plan = { ctx ->
                if (ctx.connIndex == 1) ConnPlan(capResponseBytes = 100_000) else ConnPlan()
            })
        )
        val host = download(43, "/bounded-first", 4)
        awaitSuccess(host)
        assertChecksumMatches(host, bytes)
        assertEquals(bytes.size.toLong(), host.initInfo?.fileSize, "the total must come from Content-Range, not the part length")
        assertTrue(host.seenProgress.all { it in 0..100 }, "progress must never exceed 100%, saw ${host.seenProgress}")
    }

    /**
     * A chunked response that keeps sending past the requested range must not be
     * written or counted past the chunk/file bound: the extra bytes are not part
     * of any chunk, and counting them is what pushed progress over 100%.
     */
    @Test
    fun chunkedResponseWithExtraBytes_stopsAtTheFileBound() {
        val bytes = randomData(400_000, 44)
        server.register(
            "/overshoot", Endpoint(bytes, plan = {
                ConnPlan(omitContentLength = true, overshootBytes = 50_000)
            })
        )
        val host = download(44, "/overshoot", 4)
        awaitSuccess(host)
        assertChecksumMatches(host, bytes)
        assertTrue(host.seenProgress.all { it in 0..100 }, "progress must never exceed 100%, saw ${host.seenProgress}")
    }

    @Test
    fun noLengthAndNoRanges_completesWithSizeUnknown() {
        val bytes = randomData(250_000, 42)
        server.register(
            "/chunked-plain", Endpoint(bytes, plan = { ConnPlan(omitContentLength = true, ignoreRange = true) })
        )
        val host = download(2, "/chunked-plain", 4)
        awaitSuccess(host)
        assertChecksumMatches(host, bytes)
        assertNull(host.initInfo?.fileSize, "the server states no size at all")
        assertEquals(0, host.seenProgress.first(), "no percentage before the end")
        assertEquals(100, host.seenProgress.last(), "the end is still reported as finished")
    }
}
