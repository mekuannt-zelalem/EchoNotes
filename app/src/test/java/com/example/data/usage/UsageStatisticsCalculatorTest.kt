package com.example.data.usage

import com.example.data.local.db.AppUsageSessionEntity
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar

class UsageStatisticsCalculatorTest {

    @Test
    fun `daily stats split overnight sessions and average sessions opened today`() {
        val todayStart = startOfDay()
        val yesterdayAt2330 = todayStart - 30 * MINUTE
        val todayAt1000 = todayStart + 10 * HOUR
        val todayAt1200 = todayStart + 12 * HOUR
        val now = todayAt1200 + 15 * MINUTE
        val sessions = listOf(
            session("overnight", yesterdayAt2330, todayStart + 30 * MINUTE, 60 * MINUTE),
            session("completed", todayAt1000, todayAt1000 + 30 * MINUTE, 30 * MINUTE),
            session("active", todayAt1200, null, 0L)
        )

        val result = UsageStatisticsCalculator.calculateToday(sessions, now)

        assertEquals(75 * MINUTE, result.totalMillis)
        assertEquals(2, result.openCount)
        assertEquals(22 * MINUTE + 30_000L, result.averageSessionMillis)
        assertEquals(30 * MINUTE, result.longestSessionMillis)
    }

    @Test
    fun `weekly chart begins Monday and splits usage by local day`() {
        val monday = startOfDay().let { today ->
            Calendar.getInstance().apply {
                timeInMillis = today
                val daysSinceMonday = (get(Calendar.DAY_OF_WEEK) - Calendar.MONDAY + 7) % 7
                add(Calendar.DAY_OF_YEAR, -daysSinceMonday)
            }.timeInMillis
        }
        val tuesday = addDays(monday, 1)
        val now = addDays(tuesday, 1)
        val sessions = listOf(
            session("monday", monday + HOUR, monday + 2 * HOUR, HOUR),
            session("tuesday", tuesday + HOUR, tuesday + 3 * HOUR, 2 * HOUR)
        )

        val result = UsageStatisticsCalculator.calculateCurrentWeek(sessions, now)

        assertEquals(monday, result.startAt)
        assertEquals(3 * HOUR, result.totalMillis)
        assertEquals(Calendar.MONDAY, Calendar.getInstance().apply {
            timeInMillis = result.days.first().startAt
        }.get(Calendar.DAY_OF_WEEK))
        assertEquals(HOUR, result.days[0].totalMillis)
        assertEquals(2 * HOUR, result.days[1].totalMillis)
        assertEquals(result.days[1], result.mostActiveDay)
    }

    private fun session(
        id: String,
        start: Long,
        end: Long?,
        duration: Long
    ) = AppUsageSessionEntity(
        id = id,
        startedAt = start,
        endedAt = end,
        durationMillis = duration,
        lastActiveAt = end ?: start
    )

    private fun startOfDay(): Long = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun addDays(time: Long, days: Int): Long =
        Calendar.getInstance().apply {
            timeInMillis = time
            add(Calendar.DAY_OF_YEAR, days)
        }.timeInMillis

    private companion object {
        const val MINUTE = 60_000L
        const val HOUR = 60 * MINUTE
    }
}
