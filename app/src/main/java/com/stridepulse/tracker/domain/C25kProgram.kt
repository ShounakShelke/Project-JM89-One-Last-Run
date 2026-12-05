package com.stridepulse.tracker.domain

enum class IntervalPhase(val label: String) {
    WARMUP("Brisk Warm-Up Walk"),
    RUN("Run"),
    WALK("Recover Walk"),
    COOLDOWN("Cool-Down Walk")
}

data class WorkoutInterval(
    val phase: IntervalPhase,
    val durationSec: Int
)

data class C25kSession(
    val id: String,
    val week: Int,
    val day: Int,
    val title: String,
    val summary: String,
    val intervals: List<WorkoutInterval>
) {
    val totalDurationSec: Int get() = intervals.sumOf { it.durationSec }
}

object C25kProgram {
    private fun repeatIntervals(cycles: Int, runSec: Int, walkSec: Int): List<WorkoutInterval> {
        val list = mutableListOf(WorkoutInterval(IntervalPhase.WARMUP, 300))
        repeat(cycles) { index ->
            list.add(WorkoutInterval(IntervalPhase.RUN, runSec))
            if (index < cycles - 1 || walkSec > 0) {
                list.add(WorkoutInterval(IntervalPhase.WALK, walkSec))
            }
        }
        list.add(WorkoutInterval(IntervalPhase.COOLDOWN, 300))
        return list
    }

    val allSessions: List<C25kSession> = buildList {
        for (d in 1..3) add(
            C25kSession("W1D$d", 1, d, "Week 1 · Day $d", "8 × (1m Run / 1.5m Walk)", repeatIntervals(8, 60, 90))
        )
        for (d in 1..3) add(
            C25kSession("W2D$d", 2, d, "Week 2 · Day $d", "6 × (1.5m Run / 2m Walk)", repeatIntervals(6, 90, 120))
        )
        for (d in 1..3) add(
            C25kSession(
                "W3D$d", 3, d, "Week 3 · Day $d", "2 × (1.5m Run / 1.5m Walk / 3m Run / 3m Walk)",
                listOf(
                    WorkoutInterval(IntervalPhase.WARMUP, 300),
                    WorkoutInterval(IntervalPhase.RUN, 90),
                    WorkoutInterval(IntervalPhase.WALK, 90),
                    WorkoutInterval(IntervalPhase.RUN, 180),
                    WorkoutInterval(IntervalPhase.WALK, 180),
                    WorkoutInterval(IntervalPhase.RUN, 90),
                    WorkoutInterval(IntervalPhase.WALK, 90),
                    WorkoutInterval(IntervalPhase.RUN, 180),
                    WorkoutInterval(IntervalPhase.COOLDOWN, 300)
                )
            )
        )
        for (d in 1..3) add(
            C25kSession(
                "W4D$d", 4, d, "Week 4 · Day $d", "3m / 5m / 3m / 5m Run Intervals",
                listOf(
                    WorkoutInterval(IntervalPhase.WARMUP, 300),
                    WorkoutInterval(IntervalPhase.RUN, 180),
                    WorkoutInterval(IntervalPhase.WALK, 90),
                    WorkoutInterval(IntervalPhase.RUN, 300),
                    WorkoutInterval(IntervalPhase.WALK, 150),
                    WorkoutInterval(IntervalPhase.RUN, 180),
                    WorkoutInterval(IntervalPhase.WALK, 90),
                    WorkoutInterval(IntervalPhase.RUN, 300),
                    WorkoutInterval(IntervalPhase.COOLDOWN, 300)
                )
            )
        )
        add(
            C25kSession(
                "W5D1", 5, 1, "Week 5 · Day 1", "3 × (5m Run / 3m Walk)",
                listOf(
                    WorkoutInterval(IntervalPhase.WARMUP, 300),
                    WorkoutInterval(IntervalPhase.RUN, 300),
                    WorkoutInterval(IntervalPhase.WALK, 180),
                    WorkoutInterval(IntervalPhase.RUN, 300),
                    WorkoutInterval(IntervalPhase.WALK, 180),
                    WorkoutInterval(IntervalPhase.RUN, 300),
                    WorkoutInterval(IntervalPhase.COOLDOWN, 300)
                )
            )
        )
        add(
            C25kSession(
                "W5D2", 5, 2, "Week 5 · Day 2", "8m Run / 5m Walk / 8m Run",
                listOf(
                    WorkoutInterval(IntervalPhase.WARMUP, 300),
                    WorkoutInterval(IntervalPhase.RUN, 480),
                    WorkoutInterval(IntervalPhase.WALK, 300),
                    WorkoutInterval(IntervalPhase.RUN, 480),
                    WorkoutInterval(IntervalPhase.COOLDOWN, 300)
                )
            )
        )
        add(
            C25kSession(
                "W5D3", 5, 3, "Week 5 · Day 3", "20m Continuous Run Milestone",
                listOf(
                    WorkoutInterval(IntervalPhase.WARMUP, 300),
                    WorkoutInterval(IntervalPhase.RUN, 1200),
                    WorkoutInterval(IntervalPhase.COOLDOWN, 300)
                )
            )
        )
        add(
            C25kSession(
                "W6D1", 6, 1, "Week 6 · Day 1", "5m / 8m / 5m Run Intervals",
                listOf(
                    WorkoutInterval(IntervalPhase.WARMUP, 300),
                    WorkoutInterval(IntervalPhase.RUN, 300),
                    WorkoutInterval(IntervalPhase.WALK, 180),
                    WorkoutInterval(IntervalPhase.RUN, 480),
                    WorkoutInterval(IntervalPhase.WALK, 180),
                    WorkoutInterval(IntervalPhase.RUN, 300),
                    WorkoutInterval(IntervalPhase.COOLDOWN, 300)
                )
            )
        )
        add(
            C25kSession(
                "W6D2", 6, 2, "Week 6 · Day 2", "10m Run / 3m Walk / 10m Run",
                listOf(
                    WorkoutInterval(IntervalPhase.WARMUP, 300),
                    WorkoutInterval(IntervalPhase.RUN, 600),
                    WorkoutInterval(IntervalPhase.WALK, 180),
                    WorkoutInterval(IntervalPhase.RUN, 600),
                    WorkoutInterval(IntervalPhase.COOLDOWN, 300)
                )
            )
        )
        add(
            C25kSession(
                "W6D3", 6, 3, "Week 6 · Day 3", "22m Continuous Run",
                listOf(
                    WorkoutInterval(IntervalPhase.WARMUP, 300),
                    WorkoutInterval(IntervalPhase.RUN, 1320),
                    WorkoutInterval(IntervalPhase.COOLDOWN, 300)
                )
            )
        )
        for (d in 1..3) add(
            C25kSession(
                "W7D$d", 7, d, "Week 7 · Day $d", "25m Continuous Run",
                listOf(
                    WorkoutInterval(IntervalPhase.WARMUP, 300),
                    WorkoutInterval(IntervalPhase.RUN, 1500),
                    WorkoutInterval(IntervalPhase.COOLDOWN, 300)
                )
            )
        )
        for (d in 1..3) add(
            C25kSession(
                "W8D$d", 8, d, "Week 8 · Day $d", "28m Continuous Run",
                listOf(
                    WorkoutInterval(IntervalPhase.WARMUP, 300),
                    WorkoutInterval(IntervalPhase.RUN, 1680),
                    WorkoutInterval(IntervalPhase.COOLDOWN, 300)
                )
            )
        )
        for (d in 1..3) add(
            C25kSession(
                "W9D$d", 9, d, "Week 9 · Day $d", "30m 5K Graduation Run",
                listOf(
                    WorkoutInterval(IntervalPhase.WARMUP, 300),
                    WorkoutInterval(IntervalPhase.RUN, 1800),
                    WorkoutInterval(IntervalPhase.COOLDOWN, 300)
                )
            )
        )
    }

    fun findById(id: String): C25kSession = allSessions.firstOrNull { it.id == id } ?: allSessions.first()
}
