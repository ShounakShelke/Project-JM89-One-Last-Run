package com.stridepulse.tracker.service

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Binder
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import android.graphics.BitmapFactory
import com.stridepulse.tracker.MainActivity
import com.stridepulse.tracker.R
import com.stridepulse.tracker.data.RunSessionEntity
import com.stridepulse.tracker.data.StrideDatabase
import com.stridepulse.tracker.data.TrackPointEntity
import com.stridepulse.tracker.domain.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.ArrayDeque

data class LiveTrackingState(
    val isTracking: Boolean = false,
    val isPaused: Boolean = false,
    val selectedSession: C25kSession = C25kProgram.allSessions.first(),
    val currentIntervalIndex: Int = 0,
    val intervalRemainingSec: Int = 300,
    val currentPhase: IntervalPhase = IntervalPhase.WARMUP,
    val movingTimeSec: Long = 0L,
    val elapsedTimeSec: Long = 0L,
    val distanceMeters: Double = 0.0,
    val currentPaceSecPerKm: Long = 0L,
    val avgPaceSecPerKm: Long = 0L,
    val cadenceSpm: Int = 0,
    val totalSteps: Int = 0,
    val caloriesKcal: Int = 0,
    val elevationGainMeters: Double = 0.0,
    val routeSamples: List<GpsSample> = emptyList(),
    val cueVerbosity: CueVerbosity = CueVerbosity.FULL,
    val lastSavedSessionId: Long? = null
)

class TrackingService : LifecycleService(), LocationListener, SensorEventListener {

    inner class LocalBinder : Binder() {
        fun getService(): TrackingService = this@TrackingService
    }

    private val binder = LocalBinder()
    private val _state = MutableStateFlow(LiveTrackingState())
    val state: StateFlow<LiveTrackingState> = _state.asStateFlow()

    private lateinit var locationManager: LocationManager
    private lateinit var sensorManager: SensorManager
    private var voiceCoach: VoiceCoachManager? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var timerJob: Job? = null

    private var sessionStartMs: Long = 0L
    private var initialStepCounter: Int? = null
    private val recentStepTimestamps = ArrayDeque<Long>()
    private var lastAnnouncedKm = 0
    private var runPhaseSeconds = 0L
    private var walkPhaseSeconds = 0L
    private var lastAltitude: Double? = null

    companion object {
        private const val CHANNEL_ID = "stridepulse_tracking"
        private const val NOTIF_ID = 1001
    }

    override fun onCreate() {
        super.onCreate()
        locationManager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        voiceCoach = VoiceCoachManager(this)
        createNotificationChannel()
    }

    override fun onBind(intent: Intent): IBinder {
        super.onBind(intent)
        return binder
    }

    fun selectC25kSession(session: C25kSession) {
        if (_state.value.isTracking) return
        val firstInterval = session.intervals.first()
        _state.update {
            it.copy(
                selectedSession = session,
                currentIntervalIndex = 0,
                intervalRemainingSec = firstInterval.durationSec,
                currentPhase = firstInterval.phase
            )
        }
    }

    fun setCueVerbosity(verbosity: CueVerbosity) {
        _state.update { it.copy(cueVerbosity = verbosity) }
    }

    @SuppressLint("MissingPermission")
    fun startRun() {
        if (_state.value.isTracking) return
        val session = _state.value.selectedSession
        val first = session.intervals.first()
        sessionStartMs = System.currentTimeMillis()
        initialStepCounter = null
        recentStepTimestamps.clear()
        lastAnnouncedKm = 0
        runPhaseSeconds = 0L
        walkPhaseSeconds = 0L
        lastAltitude = null

        _state.value = LiveTrackingState(
            isTracking = true,
            isPaused = false,
            selectedSession = session,
            currentIntervalIndex = 0,
            intervalRemainingSec = first.durationSec,
            currentPhase = first.phase,
            cueVerbosity = _state.value.cueVerbosity
        )

        acquireWakeLockSafely()
        startForeground(NOTIF_ID, buildNotification("Tracking ${session.title}"))

        runCatching {
            locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 3000L, 2f, this)
        }
        sensorManager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL)
        }
        sensorManager.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR)?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL)
        }

        voiceCoach?.speakCue(
            "Starting ${session.title}. Begin with ${first.phase.label}.",
            _state.value.cueVerbosity,
            isEssential = true
        )
        startTicker()
    }

    fun togglePause() {
        val current = _state.value
        if (!current.isTracking) return
        val nextPaused = !current.isPaused
        _state.update { it.copy(isPaused = nextPaused) }
        voiceCoach?.speakCue(
            if (nextPaused) "Workout paused" else "Resuming workout",
            current.cueVerbosity,
            isEssential = true
        )
    }

    fun stopAndSaveRun(userWeightKg: Float = 70f, shoeName: String = "Primary Trainers") {
        val snap = _state.value
        if (!snap.isTracking) return

        cleanupSensorsAndTimers()
        voiceCoach?.speakCue("Workout complete. Great job!", snap.cueVerbosity, isEssential = true)

        lifecycleScope.launch(Dispatchers.IO) {
            val db = StrideDatabase.getInstance(applicationContext)
            val entity = RunSessionEntity(
                startTimeMs = sessionStartMs,
                endTimeMs = System.currentTimeMillis(),
                c25kId = snap.selectedSession.id,
                c25kTitle = snap.selectedSession.title,
                totalDistanceMeters = snap.distanceMeters,
                movingTimeSec = snap.movingTimeSec,
                elapsedTimeSec = snap.elapsedTimeSec,
                avgPaceSecPerKm = snap.avgPaceSecPerKm,
                avgCadenceSpm = snap.cadenceSpm,
                totalSteps = snap.totalSteps,
                caloriesKcal = RunMathEngine.estimateCalories(runPhaseSeconds, walkPhaseSeconds, userWeightKg),
                elevationGainMeters = snap.elevationGainMeters,
                shoeName = shoeName
            )
            val newId = db.runDao().insertSession(entity)
            val points = snap.routeSamples.map {
                TrackPointEntity(
                    sessionId = newId,
                    timestampMs = it.timestampMs,
                    latitude = it.latitude,
                    longitude = it.longitude,
                    altitudeMeters = it.altitudeMeters,
                    accuracyMeters = it.accuracyMeters,
                    speedMps = it.speedMps,
                    phaseName = it.phase.name,
                    cadenceSpm = it.cadenceSpm
                )
            }
            if (points.isNotEmpty()) {
                db.runDao().insertTrackPoints(points)
            }
            _state.value = LiveTrackingState(
                selectedSession = snap.selectedSession,
                cueVerbosity = snap.cueVerbosity,
                lastSavedSessionId = newId
            )
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun startTicker() {
        timerJob?.cancel()
        timerJob = lifecycleScope.launch {
            while (isActive && _state.value.isTracking) {
                delay(1000L)
                val s = _state.value
                val nextElapsed = s.elapsedTimeSec + 1L
                if (s.isPaused) {
                    _state.update { it.copy(elapsedTimeSec = nextElapsed) }
                    continue
                }

                val nextMoving = s.movingTimeSec + 1L
                if (s.currentPhase == IntervalPhase.RUN) runPhaseSeconds++ else walkPhaseSeconds++

                var nextRemaining = s.intervalRemainingSec - 1
                var nextIdx = s.currentIntervalIndex
                var nextPhase = s.currentPhase
                val intervals = s.selectedSession.intervals

                if (nextRemaining in 1..3) {
                    voiceCoach?.speakCue("$nextRemaining", s.cueVerbosity, isEssential = false)
                }

                if (nextRemaining <= 0) {
                    if (nextIdx + 1 < intervals.size) {
                        nextIdx += 1
                        val upcoming = intervals[nextIdx]
                        nextPhase = upcoming.phase
                        nextRemaining = upcoming.durationSec
                        val mins = upcoming.durationSec / 60
                        val secs = upcoming.durationSec % 60
                        val timeText = if (secs == 0) "$mins minutes" else "$mins minutes $secs seconds"
                        voiceCoach?.speakCue(
                            "${upcoming.phase.label} for $timeText",
                            s.cueVerbosity,
                            isEssential = false
                        )
                    } else {
                        nextRemaining = 0
                    }
                }

                val avgPace = if (s.distanceMeters >= 20.0) {
                    (nextMoving / (s.distanceMeters / 1000.0)).toLong()
                } else 0L

                val liveCadence = computeRollingCadence()
                val kcal = RunMathEngine.estimateCalories(runPhaseSeconds, walkPhaseSeconds)

                _state.update {
                    it.copy(
                        elapsedTimeSec = nextElapsed,
                        movingTimeSec = nextMoving,
                        intervalRemainingSec = nextRemaining,
                        currentIntervalIndex = nextIdx,
                        currentPhase = nextPhase,
                        avgPaceSecPerKm = avgPace,
                        cadenceSpm = liveCadence,
                        caloriesKcal = kcal
                    )
                }
            }
        }
    }

    override fun onLocationChanged(location: Location) {
        val s = _state.value
        if (!s.isTracking || s.isPaused) return

        val candidate = GpsSample(
            timestampMs = System.currentTimeMillis(),
            latitude = location.latitude,
            longitude = location.longitude,
            altitudeMeters = location.altitude,
            accuracyMeters = location.accuracy,
            speedMps = location.speed,
            phase = s.currentPhase,
            cadenceSpm = s.cadenceSpm
        )

        val prev = s.routeSamples.lastOrNull()
        if (!RunMathEngine.isValidNextSample(prev, candidate)) return

        val deltaDist = if (prev != null) {
            RunMathEngine.haversineMeters(prev.latitude, prev.longitude, candidate.latitude, candidate.longitude)
        } else 0.0

        val newDist = s.distanceMeters + deltaDist
        var newGain = s.elevationGainMeters
        if (location.hasAltitude()) {
            val prevAlt = lastAltitude
            if (prevAlt != null && location.altitude - prevAlt > 1.0) {
                newGain += (location.altitude - prevAlt)
            }
            lastAltitude = location.altitude
        }

        val currentPace = if (location.hasSpeed() && location.speed > 0.4f) {
            (1000f / location.speed).toLong()
        } else s.avgPaceSecPerKm

        val completedKm = (newDist / 1000.0).toInt()
        if (completedKm > lastAnnouncedKm) {
            lastAnnouncedKm = completedKm
            val paceStr = RunMathEngine.formatPace(s.avgPaceSecPerKm).replace(":", " minutes ") + " seconds"
            voiceCoach?.speakCue(
                "Kilometer $completedKm completed. Average pace $paceStr per kilometer.",
                s.cueVerbosity,
                isEssential = false
            )
        }

        _state.update {
            it.copy(
                distanceMeters = newDist,
                currentPaceSecPerKm = currentPace,
                elevationGainMeters = newGain,
                routeSamples = it.routeSamples + candidate
            )
        }
    }

    override fun onSensorChanged(event: SensorEvent) {
        val s = _state.value
        if (!s.isTracking || s.isPaused) return
        val now = System.currentTimeMillis()
        when (event.sensor.type) {
            Sensor.TYPE_STEP_COUNTER -> {
                val raw = event.values[0].toInt()
                if (initialStepCounter == null) initialStepCounter = raw
                val delta = (raw - (initialStepCounter ?: raw)).coerceAtLeast(0)
                _state.update { it.copy(totalSteps = delta) }
            }
            Sensor.TYPE_STEP_DETECTOR -> {
                recentStepTimestamps.addLast(now)
                while (recentStepTimestamps.isNotEmpty() && now - recentStepTimestamps.first() > 15_000L) {
                    recentStepTimestamps.removeFirst()
                }
            }
        }
    }

    private fun computeRollingCadence(): Int {
        val now = System.currentTimeMillis()
        while (recentStepTimestamps.isNotEmpty() && now - recentStepTimestamps.first() > 15_000L) {
            recentStepTimestamps.removeFirst()
        }
        return recentStepTimestamps.size * 4
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    private fun acquireWakeLockSafely() {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "StridePulse::RunWakeLock").apply {
            acquire(3 * 60 * 60 * 1000L)
        }
    }

    private fun cleanupSensorsAndTimers() {
        timerJob?.cancel()
        timerJob = null
        runCatching { locationManager.removeUpdates(this) }
        runCatching { sensorManager.unregisterListener(this) }
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        wakeLock = null
    }

    override fun onDestroy() {
        cleanupSensorsAndTimers()
        voiceCoach?.shutdown()
        voiceCoach = null
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Active Run Tracking",
            NotificationManager.IMPORTANCE_LOW
        )
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(channel)
    }

    private fun buildNotification(text: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Project JM89 · One-Last-Run")
            .setContentText(text)
            .setSmallIcon(R.drawable.ic_jm89_notification)
            .setLargeIcon(BitmapFactory.decodeResource(resources, R.drawable.jm89_logo))
            .setColor(0xFFB347FF.toInt())
            .setContentIntent(openIntent)
            .setOngoing(true)
            .build()
    }
}
