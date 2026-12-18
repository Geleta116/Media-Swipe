package com.mediaswipe.app.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.concurrent.TimeUnit

class DaysLeftTest {
    private val now = 1_000_000_000L
    private val day = TimeUnit.DAYS.toMillis(1)

    @Test
    fun justTrashedShowsFullThirtyDays() = assertEquals("30 days left", daysLeft(now + 30 * day - 60_000, now))

    @Test
    fun lessThanADayLeftShowsOneDay() = assertEquals("1 day left", daysLeft(now + 1, now))

    @Test
    fun expiredShowsDeletingNow() {
        assertEquals("Deleting now", daysLeft(now, now))
        assertEquals("Deleting now", daysLeft(now - day, now))
    }
}
