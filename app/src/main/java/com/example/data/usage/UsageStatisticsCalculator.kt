package com.example.data.usage

import com.example.data.local.db.AppUsageSessionEntity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class DailyUsageStatistics(
    val totalMillis: Long,
    val openCount: Int,
    val averageSessionMillis: Long,
    val longestSessionMillis: Long
)

data class UsageDay(
    val startAt: Long,
    val label: String,
    val totalMillis: Long
)

data class WeeklyUsageStatistics(
    val startAt: Long,
    val endAt: Long,
    val totalMillis: Long,
    val dailyAverageMillis: Long,
    val mostActiveDay: UsageDay,
    val previousPeriodMillis: Long,
    val previousPeriodLabel: String,
    val days: List<UsageDay>
)

object UsageStatisticsCalculator {
    fun calculateToday(sessions: List<AppUsageSessionEntity>, now: Long): DailyUsageStatistics {
        val start = startOfDay(now)
        val end = addDays(start, 1)
        val dailySessions = sessions.filter { it.startedAt in start until end }
        val sessionDurations = dailySessions.map { sessionDuration(it, now) }

        return DailyUsageStatistics(
            totalMillis = usageBetween(sessions, start, minOf(end, now), now),
            openCount = dailySessions.size,
            averageSessionMillis = sessionDurations.averageMillis(),
            longestSessionMillis = sessionDurations.maxOrNull() ?: 0L
        )
    }

    fun calculateCurrentWeek(sessions: List<AppUsageSessionEntity>, now: Long): WeeklyUsageStatistics {
        val weekStart = startOfWeek(now)
        val weekEnd = addDays(weekStart, 7)
        val dayStarts = (0..6).map { addDays(weekStart, it) }
        val dateFormatter = SimpleDateFormat("EEE", Locale.getDefault())
        val days = dayStarts.map { dayStart ->
            val dayEnd = addDays(dayStart, 1)
            UsageDay(
                startAt = dayStart,
                label = dateFormatter.format(Date(dayStart)),
                totalMillis = usageBetween(sessions, dayStart, minOf(dayEnd, now), now)
            )
        }
        val elapsedDayCount = dayStarts.count { it <= now }.coerceAtLeast(1)
        val total = days.sumOf(UsageDay::totalMillis)
        val comparisonEnd = addDays(now, -7)
        val previousWeekStart = addDays(weekStart, -7)
        val previousTotal = usageBetween(sessions, previousWeekStart, comparisonEnd, now)

        return WeeklyUsageStatistics(
            startAt = weekStart,
            endAt = addDays(weekEnd, -1),
            totalMillis = total,
            dailyAverageMillis = total / elapsedDayCount,
            mostActiveDay = days.maxByOrNull(UsageDay::totalMillis) ?: days.first(),
            previousPeriodMillis = previousTotal,
            previousPeriodLabel = "Same period last week",
            days = days
        )
    }

    private fun usageBetween(
        sessions: List<AppUsageSessionEntity>,
        rangeStart: Long,
        rangeEnd: Long,
        now: Long
    ): Long {
        if (rangeEnd <= rangeStart) return 0L
        return sessions.sumOf { session ->
            val sessionEnd = session.endedAt ?: now
            val overlapStart = maxOf(session.startedAt, rangeStart)
            val overlapEnd = minOf(sessionEnd, rangeEnd)
            if (overlapEnd <= overlapStart) {
                0L
            } else {
                val wallDuration = (sessionEnd - session.startedAt).coerceAtLeast(0L)
                val duration = sessionDuration(session, now)
                if (wallDuration == 0L) {
                    if (session.startedAt in rangeStart until rangeEnd) duration else 0L
                } else {
                    (duration.toDouble() * (overlapEnd - overlapStart) / wallDuration)
                        .toLong()
                        .coerceAtLeast(0L)
                }
            }
        }
    }

    private fun sessionDuration(session: AppUsageSessionEntity, now: Long): Long {
        val measured = if (session.endedAt == null) {
            maxOf(session.durationMillis, (now - session.startedAt).coerceAtLeast(0L))
        } else {
            session.durationMillis
        }
        return measured.takeIf { it > 0L }
            ?: (session.endedAt?.minus(session.startedAt) ?: 0L).coerceAtLeast(0L)
    }

    private fun List<Long>.averageMillis(): Long =
        if (isEmpty()) 0L else (sum().toDouble() / size).toLong()

    private fun startOfDay(time: Long): Long = Calendar.getInstance().apply {
        timeInMillis = time
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun startOfWeek(time: Long): Long {
        val calendar = Calendar.getInstance().apply {
            timeInMillis = startOfDay(time)
            val daysSinceMonday = (get(Calendar.DAY_OF_WEEK) - Calendar.MONDAY + 7) % 7
            add(Calendar.DAY_OF_YEAR, -daysSinceMonday)
        }
        return calendar.timeInMillis
    }

    private fun addDays(time: Long, days: Int): Long =
        Calendar.getInstance().apply {
            timeInMillis = time
            add(Calendar.DAY_OF_YEAR, days)
        }.timeInMillis
}
