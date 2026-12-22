package com.example.ui.screentime

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.db.AppUsageSessionDao
import com.example.data.usage.DailyUsageStatistics
import com.example.data.usage.UsageDay
import com.example.data.usage.UsageStatisticsCalculator
import com.example.data.usage.WeeklyUsageStatistics
import com.example.ui.theme.StitchBackground
import com.example.ui.theme.StitchCardOutline
import com.example.ui.theme.StitchCyan
import com.example.ui.theme.StitchPurple
import com.example.ui.theme.StitchPurpleContainer
import com.example.ui.theme.StitchPurpleText
import com.example.ui.theme.StitchSurface
import com.example.ui.theme.StitchSurfaceVariant
import com.example.ui.theme.StitchTextMuted
import com.example.ui.theme.StitchTextPrimary
import com.example.ui.theme.StitchTextSecondary
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScreenTimeScreen(
    usageSessionDao: AppUsageSessionDao,
    onNavigateBack: () -> Unit
) {
    val sessions by usageSessionDao.observeSessions().collectAsState(initial = emptyList())
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(STATS_REFRESH_INTERVAL_MILLIS)
            now = System.currentTimeMillis()
        }
    }

    val today = remember(sessions, now) {
        UsageStatisticsCalculator.calculateToday(sessions, now)
    }
    val week = remember(sessions, now) {
        UsageStatisticsCalculator.calculateCurrentWeek(sessions, now)
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(StitchBackground)
            .statusBarsPadding()
            .navigationBarsPadding(),
        containerColor = StitchBackground,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Screen Time",
                            color = StitchTextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Your EchoNotes usage",
                            color = StitchTextSecondary,
                            fontSize = 12.sp
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = StitchTextPrimary
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = StitchBackground)
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = StitchBackground,
                contentColor = StitchPurple
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Daily") },
                    icon = {
                        Icon(
                            imageVector = Icons.Default.AccessTime,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Weekly") },
                    icon = {
                        Icon(
                            imageVector = Icons.Default.CalendarMonth,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                )
            }

            if (selectedTab == 0) {
                DailyUsageContent(today = today, now = now)
            } else {
                WeeklyUsageContent(week = week)
            }
        }
    }
}

@Composable
private fun DailyUsageContent(today: DailyUsageStatistics, now: Long) {
    val date = remember(now) {
        SimpleDateFormat("EEEE, MMMM d", Locale.getDefault()).format(Date(now))
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(18.dp))
        Text(date, color = StitchTextSecondary, fontSize = 14.sp)
        Spacer(modifier = Modifier.height(12.dp))
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = StitchPurpleContainer),
            border = androidx.compose.foundation.BorderStroke(1.dp, StitchPurple.copy(alpha = 0.35f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(StitchPurple.copy(alpha = 0.22f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.AccessTime,
                        contentDescription = null,
                        tint = StitchPurpleText,
                        modifier = Modifier.size(25.dp)
                    )
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column {
                    Text("Time in EchoNotes today", color = StitchTextSecondary, fontSize = 13.sp)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        formatDuration(today.totalMillis),
                        color = StitchTextPrimary,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(14.dp))
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MetricCard(
                    label = "Opens today",
                    value = today.openCount.toString(),
                    modifier = Modifier.weight(1f)
                )
                MetricCard(
                    label = "Average session",
                    value = formatDuration(today.averageSessionMillis),
                    modifier = Modifier.weight(1f)
                )
            }
            MetricCard(
                label = "Longest session",
                value = formatDuration(today.longestSessionMillis),
                modifier = Modifier.fillMaxWidth()
            )
        }
        Spacer(modifier = Modifier.height(18.dp))
        Text(
            text = "Only time while EchoNotes is in the foreground is counted.",
            color = StitchTextMuted,
            fontSize = 12.sp,
            lineHeight = 18.sp,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
    }
}

@Composable
private fun WeeklyUsageContent(week: WeeklyUsageStatistics) {
    val dateFormat = remember { SimpleDateFormat("MMM d", Locale.getDefault()) }
    val weekRange = remember(week.startAt, week.endAt) {
        "${dateFormat.format(Date(week.startAt))} – ${dateFormat.format(Date(week.endAt))}"
    }
    val difference = week.totalMillis - week.previousPeriodMillis
    val changeLabel = when {
        week.previousPeriodMillis == 0L && week.totalMillis > 0L -> "New this period"
        week.previousPeriodMillis == 0L -> "No usage in either period"
        else -> {
            val percentage = (difference * 100.0 / week.previousPeriodMillis).toInt()
            "${if (percentage > 0) "+" else ""}$percentage% ${week.previousPeriodLabel.lowercase(Locale.getDefault())}"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(18.dp))
        Text(weekRange, color = StitchTextSecondary, fontSize = 14.sp)
        Spacer(modifier = Modifier.height(12.dp))
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = StitchSurface),
            border = androidx.compose.foundation.BorderStroke(1.dp, StitchCardOutline)
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Text("This week", color = StitchTextSecondary, fontSize = 13.sp)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    formatDuration(week.totalMillis),
                    color = StitchTextPrimary,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    WeekSummaryItem("Daily average", formatDuration(week.dailyAverageMillis))
                    WeekSummaryItem("Most active", week.mostActiveDay.label)
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val trendIcon = if (difference < 0L) {
                        Icons.AutoMirrored.Filled.TrendingDown
                    } else {
                        Icons.AutoMirrored.Filled.TrendingUp
                    }
                    Icon(
                        imageVector = trendIcon,
                        contentDescription = null,
                        tint = if (difference < 0L) StitchCyan else StitchPurpleText,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "$changeLabel · ${formatDuration(week.previousPeriodMillis)} last period",
                        color = StitchTextSecondary,
                        fontSize = 12.sp
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(14.dp))
        WeeklyBarChart(days = week.days)
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "Weekly totals include only time spent with EchoNotes in the foreground.",
            color = StitchTextMuted,
            fontSize = 12.sp,
            lineHeight = 18.sp,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
    }
}

@Composable
private fun WeeklyBarChart(days: List<UsageDay>) {
    val maximum = days.maxOfOrNull(UsageDay::totalMillis)?.coerceAtLeast(1L) ?: 1L
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = StitchSurface),
        border = androidx.compose.foundation.BorderStroke(1.dp, StitchCardOutline)
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 16.dp)) {
            Text(
                text = "Usage by day",
                color = StitchTextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(138.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                days.forEach { day ->
                    val fraction = (day.totalMillis.toFloat() / maximum).coerceIn(0f, 1f)
                    Column(
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom
                    ) {
                        Text(
                            text = formatCompactDuration(day.totalMillis),
                            color = StitchTextMuted,
                            fontSize = 9.sp,
                            maxLines = 1,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(22.dp)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(StitchSurfaceVariant)
                            )
                            if (day.totalMillis > 0L) {
                                Box(
                                    modifier = Modifier
                                        .width(22.dp)
                                        .fillMaxHeight(fraction.coerceAtLeast(0.04f))
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(StitchPurple)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(5.dp))
                        Text(
                            text = day.label,
                            color = StitchTextSecondary,
                            fontSize = 10.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.height(104.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = StitchSurface),
        border = androidx.compose.foundation.BorderStroke(1.dp, StitchCardOutline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text(label, color = StitchTextSecondary, fontSize = 12.sp)
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                value,
                color = StitchTextPrimary,
                fontSize = if (value.length > 16) 12.sp else 18.sp,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 21.sp
            )
        }
    }
}

@Composable
private fun WeekSummaryItem(label: String, value: String) {
    Column {
        Text(label, color = StitchTextMuted, fontSize = 11.sp)
        Spacer(modifier = Modifier.height(3.dp))
        Text(value, color = StitchTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

private fun formatDuration(milliseconds: Long): String {
    if (milliseconds <= 0L) return "0 min"
    val totalMinutes = milliseconds / MILLIS_PER_MINUTE
    val hours = totalMinutes / MINUTES_PER_HOUR
    val minutes = totalMinutes % MINUTES_PER_HOUR
    return if (hours > 0L) "${hours}h ${minutes}m" else "${totalMinutes}m"
}

private fun formatCompactDuration(milliseconds: Long): String {
    if (milliseconds <= 0L) return "0m"
    val totalMinutes = milliseconds / MILLIS_PER_MINUTE
    return if (totalMinutes >= MINUTES_PER_HOUR) {
        "${totalMinutes / MINUTES_PER_HOUR}h"
    } else {
        "${totalMinutes}m"
    }
}

private const val MILLIS_PER_MINUTE = 60_000L
private const val MINUTES_PER_HOUR = 60L
private const val STATS_REFRESH_INTERVAL_MILLIS = 30_000L
