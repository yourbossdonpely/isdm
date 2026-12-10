// Copyright (C) 2026 Don PELY
// SPDX-License-Identifier: GPL-3.0-or-later

package isdm.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import isdm.core.downloaders.web.ProgressTracker

/**
 * The percentage invariant: whatever byte evidence a downloader hands the tracker, the
 * reported progress stays within 0..100. Overshoot here is what users saw as
 * "Downloading 104%" in the main window.
 */
class TestProgressTracker {

    /** The tracker only recomputes speed, ETA and progress once more than 500 ms have passed. */
    private fun afterAWhile() = Thread.sleep(700)

    @Test
    fun singleFileProgressIsClampedAt100() {
        val t = ProgressTracker(true)
        afterAWhile()
        // More bytes counted than the stated total: progress must still report 100, not 120.
        t.update(1200, 1000, emptyMap())
        assertEquals(100, t.progress, "progress must never exceed 100")
        assertTrue(t.eta >= 0, "ETA must not go negative at completion, was ${t.eta}")
    }

    @Test
    fun percentOnlyProgressIsClampedAt100() {
        val t = ProgressTracker(false)
        afterAWhile()
        t.update(1, null, 120f)
        assertEquals(100, t.progress, "a caller-supplied percent must be clamped too")
        assertTrue(t.eta >= 0, "ETA must not go negative above 100%, was ${t.eta}")
    }

    @Test
    fun percentOnlyProgressIsClampedAt0() {
        val t = ProgressTracker(false)
        afterAWhile()
        t.update(0, null, -25f)
        assertEquals(0, t.progress, "progress must never go below 0")
    }
}
