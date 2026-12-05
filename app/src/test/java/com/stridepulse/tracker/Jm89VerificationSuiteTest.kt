package com.stridepulse.tracker

import com.stridepulse.tracker.domain.C25kProgram
import com.stridepulse.tracker.domain.GpsSample
import com.stridepulse.tracker.domain.IntervalPhase
import com.stridepulse.tracker.domain.RunMathEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Jm89VerificationSuiteTest {

    @Test
    fun all27C25kSessionsAreValidAndOrdered() {
        val sessions = C25kProgram.allSessions
        assertEquals(27, sessions.size)
        for (week in 1..9) {
            for (day in 1..3) {
                val id = "W${week}D${day}"
                val session = C25kProgram.findById(id)
                assertEquals(id, session.id)
                assertEquals(week, session.week)
                assertEquals(day, session.day)
                assertTrue("Session $id should have intervals", session.intervals.isNotEmpty())
                assertTrue("Session $id totalDurationSec must be > 0", session.totalDurationSec > 0)
            }
        }
    }

    @Test
    fun gpsFilterRejectsInaccurateJitterAndTeleportSpikes() {
        val t0 = 1_700_000_000_000L
        val origin = GpsSample(t0, 19.0760, 72.8777, 10.0, 5.0f, 3.0f, IntervalPhase.RUN, 170)

        // First sample with good accuracy is accepted
        assertTrue(RunMathEngine.isValidNextSample(null, origin))

        // Accuracy > 20m rejected
        val poorAcc = GpsSample(t0 + 3000L, 19.0762, 72.8777, 10.0, 25.0f, 3.0f, IntervalPhase.RUN, 170)
        assertFalse(RunMathEngine.isValidNextSample(origin, poorAcc))

        // Displacement < 2.5m (jitter) rejected
        val jitter = GpsSample(t0 + 3000L, 19.076005, 72.877705, 10.0, 4.0f, 0.2f, IntervalPhase.RUN, 170)
        assertFalse(RunMathEngine.isValidNextSample(origin, jitter))

        // Teleport spike (> 12 m/s) rejected
        val teleport = GpsSample(t0 + 3000L, 19.0860, 72.8777, 10.0, 5.0f, 15.0f, IntervalPhase.RUN, 170)
        assertFalse(RunMathEngine.isValidNextSample(origin, teleport))

        // Valid ~9m move in 3s (~3.0 m/s) accepted
        val valid = GpsSample(t0 + 3000L, 19.07608, 72.8777, 10.0, 6.0f, 3.0f, IntervalPhase.RUN, 172)
        assertTrue(RunMathEngine.isValidNextSample(origin, valid))
    }

    @Test
    fun kmSplitsComputeAccuratelyOverMultiKmRun() {
        // ~0.009 degrees latitude is ~1000.75 meters. Build 2.1 km in 21 steps of 0.0009 deg (~100m each, 30s apart)
        val t0 = 1_700_000_000_000L
        val samples = (0..21).map { idx ->
            GpsSample(
                timestampMs = t0 + idx * 30_000L,
                latitude = 19.0 + idx * 0.0009,
                longitude = 72.8,
                altitudeMeters = 12.0,
                accuracyMeters = 4.0f,
                speedMps = 3.33f,
                phase = IntervalPhase.RUN,
                cadenceSpm = 172
            )
        }
        val splits = RunMathEngine.computeKmSplits(samples)
        assertEquals(2, splits.size)
        assertEquals(1, splits[0].kmNumber)
        assertEquals(2, splits[1].kmNumber)
        assertTrue(splits[0].durationSec in 290L..310L)
        assertEquals(172, splits[0].avgCadenceSpm)
    }

    @Test
    fun phaseBreakdownSeparatesRunAndWalkIntervals() {
        val t0 = 1_700_000_000_000L
        val samples = listOf(
            GpsSample(t0, 19.0000, 72.8000, 10.0, 5f, 3.0f, IntervalPhase.RUN, 170),
            GpsSample(t0 + 10_000L, 19.0003, 72.8000, 10.0, 5f, 3.3f, IntervalPhase.RUN, 172),
            GpsSample(t0 + 20_000L, 19.0004, 72.8000, 10.0, 5f, 1.1f, IntervalPhase.WALK, 110),
            GpsSample(t0 + 30_000L, 19.0005, 72.8000, 10.0, 5f, 1.1f, IntervalPhase.WALK, 112)
        )
        val breakdown = RunMathEngine.computePhaseBreakdowns(samples)
        assertEquals(2, breakdown.size)
        val runPhase = breakdown.first { it.phase == IntervalPhase.RUN }
        val walkPhase = breakdown.first { it.phase == IntervalPhase.WALK }
        assertEquals(10L, runPhase.durationSec)
        assertEquals(20L, walkPhase.durationSec)
        assertTrue(runPhase.distanceMeters > walkPhase.distanceMeters)
    }

    @Test
    fun calorieAndFormattingMathIsConsistent() {
        val kcal = RunMathEngine.estimateCalories(runSeconds = 1800L, walkSeconds = 600L, userWeightKg = 70f)
        assertEquals(359, kcal)
        assertEquals("5:30", RunMathEngine.formatPace(330L))
        assertEquals("--:--", RunMathEngine.formatPace(0L))
        assertEquals("25:00", RunMathEngine.formatDuration(1500L))
        assertEquals("1:05:00", RunMathEngine.formatDuration(3900L))
    }
}
