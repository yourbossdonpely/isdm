// Copyright (C) 2026 Don PELY
// SPDX-License-Identifier: GPL-3.0-or-later

package isdm.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import isdm.core.network.http.ContentRange

/**
 * [ContentRange.total]: the whole size a ranged answer declares. It is the only place a server that
 * sends no `Content-Length` states how big the file is, so the downloader can show a percentage.
 */
class ContentRangeTest {
    @Test
    fun oneByteProbe_givesTheWholeSize() {
        assertEquals(1234L, ContentRange.total("bytes 0-0/1234"), "a 1-byte probe")
    }

    @Test
    fun partOfAFile_givesTheWholeSizeNotThePart() {
        assertEquals(599306003L, ContentRange.total("bytes 0-2996629/599306003"), "first segment")
        assertEquals(599306003L, ContentRange.total("bytes 498794496-599306002/599306003"), "last segment")
    }

    @Test
    fun unsatisfiedRange_stillGivesTheSize() {
        assertEquals(1234L, ContentRange.total("bytes */1234"), "416 with a known total")
    }

    @Test
    fun partOfAFile_givesItsStartAndEnd() {
        assertEquals(498794496L, ContentRange.start("bytes 498794496-599306002/599306003"), "part start")
        assertEquals(599306002L, ContentRange.end("bytes 498794496-599306002/599306003"), "part end")
        assertEquals(0L, ContentRange.start("bytes 0-0/1234"), "probe start")
        assertEquals(0L, ContentRange.end("bytes 0-0/1234"), "probe end")
    }

    @Test
    fun unsatisfiedRange_hasNoStartOrEnd() {
        assertNull(ContentRange.start("bytes */1234"), "416 start")
        assertNull(ContentRange.end("bytes */1234"), "416 end")
        assertNull(ContentRange.start("garbage"), "malformed start")
        assertNull(ContentRange.end(null), "no header")
    }

    @Test
    fun unknownOrMalformed_isNull() {
        assertNull(ContentRange.total("bytes 0-99/*"), "total given as *")
        assertNull(ContentRange.total("bytes 0-99"), "no total")
        assertNull(ContentRange.total("bytes 0-99/"), "empty total")
        assertNull(ContentRange.total("bytes 0-99/abc"), "not a number")
        assertNull(ContentRange.total("bytes 0-0/0"), "a zero total means nothing to download")
        assertNull(ContentRange.total(null), "no header")
    }
}
