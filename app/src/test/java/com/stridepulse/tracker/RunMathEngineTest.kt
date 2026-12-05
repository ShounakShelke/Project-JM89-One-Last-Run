package com.stridepulse.tracker

import com.stridepulse.tracker.domain.*
import org.junit.Assert.*
import org.junit.Test

class RunMathEngineTest {

    @Test
    fun c25kProgramHas27SessionsAndValidDurations() {
        assertEquals(27, C25kProgram.allSessions.size)
        val w1d1 = C25kProgram.findById("W1D1")
        assertEquals(1, w1d1.week)
        assertEquals(1, w1d1.day)
        assertTrue(w1d1.totalDurationSec > 1500)
    }

    @Test
    fun gpsFilterRejectsHighInaccuracyAndDriftSpikes() {
        val baseTime = 1_700_000_000_000L
        val s1 = GpsSample(baseTime, 19.0760, 72.8777, 10.0, 5.0f, 2.8f, IntervalPhase.RUN, 165)
        val badAcc = GpsSample(baseTime + 3000L, 19.0761, 72.8778, 10.0, 35.0f, 2.8f, IntervalPhase.RUN, 165)
        assertFalse(RunMathEngine.isValidNextSample(s1, badAcc))

        val jitter = GpsSample(baseTime + 3000L, 19.076005, 72.877705, 10.0, 5.0f, 0.1f, IntervalPhase.RUN, 0)
        assertFalse(RunMathEngine.isValidNextSample(s1, jitter))

        val validNext = GpsSample(baseTime + 3000L, 19.07608, 72.87770, 10.0, 6.0f, 3.0f, IntervalPhase.RUN, 168)
        assertTrue(RunMathEngine.isValidNextSample(s1, validNext))
    }

    @Test
    fun calorieAndFormattingMathIsAccurate() {
        val kcal = RunMathEngine.estimateCalories(runSeconds = 1800L, walkSeconds = 600L, userWeightKg = 70f)
        assertEquals(359, kcal)
        assertEquals("05:30", RunMathEngine.formatPace(330L))
        assertEquals("25:00", RunMathEngine.formatDuration(1500L))
    }
}
