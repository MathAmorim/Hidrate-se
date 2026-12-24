package com.mathamorim.hidratese.util

import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class NotificationActiveWindowTest {

    private fun timeAt(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long {
        return Calendar.getInstance().apply {
            set(year, month, day, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun `midnight crossing window includes 00h30 when wake 08h00 and sleep 01h00`() {
        val now = timeAt(2026, Calendar.MAY, 10, 0, 30)
        val (wakeUp, sleep) = NotificationHelper.resolveActiveWindow(now, 8, 0, 1, 0)

        assertTrue("00:30 should be >= wakeUp (yesterday 08:00)", now >= wakeUp)
        assertTrue("00:30 should be < sleep (today 01:00)", now < sleep)
    }

    @Test
    fun `midnight crossing window excludes 02h00 when wake 08h00 and sleep 01h00`() {
        val now = timeAt(2026, Calendar.MAY, 10, 2, 0)
        val (wakeUp, sleep) = NotificationHelper.resolveActiveWindow(now, 8, 0, 1, 0)

        assertTrue("02:00 should be before wakeUp (today 08:00)", now < wakeUp)
        assertTrue("sleep should be after wakeUp (tomorrow 01:00)", sleep > wakeUp)
    }

    @Test
    fun `midnight crossing window includes 23h30 when wake 08h00 and sleep 01h00`() {
        val now = timeAt(2026, Calendar.MAY, 10, 23, 30)
        val (wakeUp, sleep) = NotificationHelper.resolveActiveWindow(now, 8, 0, 1, 0)

        assertTrue("23:30 should be >= wakeUp (today 08:00)", now >= wakeUp)
        assertTrue("23:30 should be < sleep (tomorrow 01:00)", now < sleep)
    }

    @Test
    fun `standard daytime window includes 14h00 and excludes 23h00`() {
        val afternoon = timeAt(2026, Calendar.MAY, 10, 14, 0)
        val (wakeDay, sleepDay) = NotificationHelper.resolveActiveWindow(afternoon, 8, 0, 22, 0)
        assertTrue(afternoon in wakeDay until sleepDay)

        val night = timeAt(2026, Calendar.MAY, 10, 23, 0)
        val (_, sleepNight) = NotificationHelper.resolveActiveWindow(night, 8, 0, 22, 0)
        assertTrue(night >= sleepNight)
    }
}
