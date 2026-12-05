package com.stridepulse.tracker.domain

import kotlin.math.*

data class GpsSample(
    val timestampMs: Long,
    val latitude: Double,
    val longitude: Double,
    val altitudeMeters: Double,
    val accuracyMeters: Float,
    val speedMps: Float,
    val phase: IntervalPhase,
    val cadenceSpm: Int
)

data class KmSplit(
    val kmNumber: Int,
    val durationSec: Long,
    val paceSecPerKm: Long,
    val avgCadenceSpm: Int
)

data class PhaseBreakdown(
    val phase: IntervalPhase,
    val distanceMeters: Double,
    val durationSec: Long,
    val paceSecPerKm: Long
)

object RunMathEngine {
    private const val EARTH_RADIUS_M = 6371000.0
    const val MAX_ACCEPTABLE_ACCURACY_M = 20.0f
    const val MIN_DISPLACEMENT_M = 2.5

    fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return EARTH_RADIUS_M * c
    }

    fun isValidNextSample(prev: GpsSample?, candidate: GpsSample): Boolean {
        if (candidate.accuracyMeters > MAX_ACCEPTABLE_ACCURACY_M) return false
        if (prev == null) return true
        val dtSec = (candidate.timestampMs - prev.timestampMs) / 1000.0
        if (dtSec <= 0.0) return false
        val dist = haversineMeters(prev.latitude, prev.longitude, candidate.latitude, candidate.longitude)
        if (dist < MIN_DISPLACEMENT_M) return false
        val impliedSpeed = dist / dtSec
        return impliedSpeed <= 12.0
    }

    fun estimateCalories(
        runSeconds: Long,
        walkSeconds: Long,
        userWeightKg: Float = 70f
    ): Int {
        val runHours = runSeconds / 3600.0
        val walkHours = walkSeconds / 3600.0
        val kcal = (9.0 * userWeightKg * runHours) + (3.8 * userWeightKg * walkHours)
        return kcal.roundToInt()
    }

    fun formatDuration(totalSec: Long): String {
        val s = max(0L, totalSec)
        val hrs = s / 3600
        val mins = (s % 3600) / 60
        val secs = s % 60
        return if (hrs > 0) "%d:%02d:%02d".format(hrs, mins, secs) else "%02d:%02d".format(mins, secs)
    }

    fun formatPace(secPerKm: Long): String {
        if (secPerKm <= 0L || secPerKm > 3599L) return "--:--"
        val mins = secPerKm / 60
        val secs = secPerKm % 60
        return "%d:%02d".format(mins, secs)
    }

    fun computeKmSplits(samples: List<GpsSample>): List<KmSplit> {
        if (samples.size < 2) return emptyList()
        val splits = mutableListOf<KmSplit>()
        var cumDist = 0.0
        var splitStartDist = 0.0
        var splitStartTime = samples.first().timestampMs
        var cadenceSum = 0L
        var cadenceCount = 0

        for (i in 1 until samples.size) {
            val prev = samples[i - 1]
            val curr = samples[i]
            val seg = haversineMeters(prev.latitude, prev.longitude, curr.latitude, curr.longitude)
            cumDist += seg
            if (curr.cadenceSpm > 0) {
                cadenceSum += curr.cadenceSpm
                cadenceCount++
            }
            if (cumDist - splitStartDist >= 1000.0) {
                val durSec = max(1L, (curr.timestampMs - splitStartTime) / 1000L)
                val avgCad = if (cadenceCount > 0) (cadenceSum / cadenceCount).toInt() else 0
                splits.add(
                    KmSplit(
                        kmNumber = splits.size + 1,
                        durationSec = durSec,
                        paceSecPerKm = durSec,
                        avgCadenceSpm = avgCad
                    )
                )
                splitStartDist += 1000.0
                splitStartTime = curr.timestampMs
                cadenceSum = 0L
                cadenceCount = 0
            }
        }
        return splits
    }

    fun computePhaseBreakdowns(samples: List<GpsSample>): List<PhaseBreakdown> {
        if (samples.size < 2) return emptyList()
        val distMap = mutableMapOf<IntervalPhase, Double>()
        val timeMap = mutableMapOf<IntervalPhase, Long>()

        for (i in 1 until samples.size) {
            val prev = samples[i - 1]
            val curr = samples[i]
            val segDist = haversineMeters(prev.latitude, prev.longitude, curr.latitude, curr.longitude)
            val segSec = max(0L, (curr.timestampMs - prev.timestampMs) / 1000L)
            if (segSec <= 15L) {
                distMap[curr.phase] = (distMap[curr.phase] ?: 0.0) + segDist
                timeMap[curr.phase] = (timeMap[curr.phase] ?: 0L) + segSec
            }
        }

        return distMap.keys.map { phase ->
            val d = distMap[phase] ?: 0.0
            val t = timeMap[phase] ?: 0L
            val pace = if (d >= 10.0) ((t / (d / 1000.0))).toLong() else 0L
            PhaseBreakdown(phase, d, t, pace)
        }
    }
}
