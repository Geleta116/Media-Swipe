package com.mediaswipe.app.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class FormatDurationTest {
    @Test
    fun formatsMinutesAndHours() {
        assertEquals("0:00", formatDuration(0))
        assertEquals("0:04", formatDuration(4_900))
        assertEquals("12:05", formatDuration(725_000))
        assertEquals("1:02:03", formatDuration(3_723_000))
    }
}
