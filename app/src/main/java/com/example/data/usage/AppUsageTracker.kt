package com.example.data.usage

import android.content.Context
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.example.data.local.db.AppDatabase
import com.example.data.local.db.AppUsageSessionDao
import com.example.data.local.db.AppUsageSessionEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID

class AppUsageTracker private constructor(context: Context) : DefaultLifecycleObserver {
    private val dao: AppUsageSessionDao =
        AppDatabase.getInstance(context.applicationContext).appUsageSessionDao()
    private val exceptionHandler = CoroutineExceptionHandler { _, error ->
        Log.e(TAG, "App usage tracking failed.", error)
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO + exceptionHandler)
    private val events = Channel<LifecycleEvent>(Channel.UNLIMITED)

    private var isObserving = false
    private var activeSessionId: String? = null
    private var activeStartedAt = 0L
    private var activeStartedElapsed = 0L
    private var heartbeatJob: kotlinx.coroutines.Job? = null

    private sealed interface LifecycleEvent {
        data class Started(val wallTime: Long, val elapsedTime: Long) : LifecycleEvent
        data class Stopped(val wallTime: Long, val elapsedTime: Long) : LifecycleEvent
    }

    init {
        scope.launch {
            for (event in events) {
                try {
                    when (event) {
                        is LifecycleEvent.Started -> startSession(event)
                        is LifecycleEvent.Stopped -> stopSession(event)
                    }
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    Log.e(TAG, "Could not save an app usage session.", error)
                }
            }
        }
    }

    @Synchronized
    fun observeProcessLifecycle() {
        if (isObserving) return
        ProcessLifecycleOwner.get().lifecycle.addObserver(this)
        isObserving = true
    }

    override fun onStart(owner: LifecycleOwner) {
        events.trySend(
            LifecycleEvent.Started(
                wallTime = System.currentTimeMillis(),
                elapsedTime = SystemClock.elapsedRealtime()
            )
        )
    }

    override fun onStop(owner: LifecycleOwner) {
        events.trySend(
            LifecycleEvent.Stopped(
                wallTime = System.currentTimeMillis(),
                elapsedTime = SystemClock.elapsedRealtime()
            )
        )
    }

    private suspend fun startSession(event: LifecycleEvent.Started) {
        if (activeSessionId != null) return

        dao.getOpenSessions().forEach { interrupted ->
            dao.finishSession(
                id = interrupted.id,
                endedAt = maxOf(interrupted.startedAt, interrupted.lastActiveAt),
                durationMillis = interrupted.durationMillis
            )
        }

        val session = AppUsageSessionEntity(
            id = UUID.randomUUID().toString(),
            startedAt = event.wallTime,
            endedAt = null,
            durationMillis = 0L,
            lastActiveAt = event.wallTime
        )
        dao.insertSession(session)
        activeSessionId = session.id
        activeStartedAt = event.wallTime
        activeStartedElapsed = event.elapsedTime

        heartbeatJob = scope.launch {
            while (isActive) {
                delay(HEARTBEAT_INTERVAL_MILLIS)
                val duration = (SystemClock.elapsedRealtime() - event.elapsedTime).coerceAtLeast(0L)
                dao.updateHeartbeat(
                    id = session.id,
                    durationMillis = duration,
                    lastActiveAt = System.currentTimeMillis()
                )
            }
        }
    }

    private suspend fun stopSession(event: LifecycleEvent.Stopped) {
        val sessionId = activeSessionId ?: return
        heartbeatJob?.cancel()
        heartbeatJob = null
        val duration = (event.elapsedTime - activeStartedElapsed).coerceAtLeast(0L)
        dao.finishSession(
            id = sessionId,
            endedAt = maxOf(activeStartedAt, event.wallTime),
            durationMillis = duration
        )
        activeSessionId = null
        activeStartedAt = 0L
        activeStartedElapsed = 0L
    }

    companion object {
        private const val TAG = "AppUsageTracker"
        private const val HEARTBEAT_INTERVAL_MILLIS = 10_000L

        @Volatile
        private var instance: AppUsageTracker? = null

        fun initialize(context: Context) {
            val tracker = instance ?: synchronized(this) {
                instance ?: AppUsageTracker(context.applicationContext).also { instance = it }
            }
            tracker.observeProcessLifecycle()
        }
    }
}
