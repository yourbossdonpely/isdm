// Copyright (C) 2026 Don PELY
// SPDX-License-Identifier: GPL-3.0-or-later

package isdm.core.network.http

/**
 * The size a ranged response declares: `Content-Range: bytes <from>-<to>/<total>` on a 206, or
 * `bytes *​/<total>` on a 416.
 *
 * This is the one place a server that sends **no** `Content-Length` still states the whole file's
 * size — chunked transfers, and download endpoints that only answer with a length when asked for a
 * range. A 206's own `Content-Length` is just the part's length, so the total has to be read from here.
 */
object ContentRange {
    /** The first byte offset of the part in [header] (`bytes <from>-<to>/<total>`), or null. */
    fun start(header: String?): Long? = rangePart(header, 0)

    /** The last byte offset of the part in [header], inclusive, or null. */
    fun end(header: String?): Long? = rangePart(header, 1)

    private fun rangePart(header: String?, index: Int): Long? {
        if (header == null) return null
        val spec = header.substringAfter("bytes", missingDelimiterValue = "")
            .trim().substringBefore(',').substringBefore('/').trim()
        return spec.split('-').getOrNull(index)?.trim()?.toLongOrNull()
    }

    /** The whole size in [header], or null when it is absent, `*`, zero or malformed. */
    fun total(header: String?): Long? {
        if (header == null) return null
        val slash = header.lastIndexOf('/')
        if (slash < 0) return null
        val total = header.substring(slash + 1).trim()
        if (total.isEmpty() || total == "*") return null
        return total.toLongOrNull()?.takeIf { it > 0 }
    }
}
