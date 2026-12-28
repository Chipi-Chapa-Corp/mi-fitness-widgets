package dev.kitkat.s5widgets.model

import java.time.LocalDate
import kotlin.math.cos
import kotlin.math.sin

data class HourlySteps(
    val hourFloat: Float,
    val steps: Long
)

enum class SleepStageKind(val code: Int) {
    AWAKE(0),
    REM(1),
    LIGHT(2),
    DEEP(3),
    SLEEPING(4);

    val isAwake: Boolean get() = this == AWAKE

    companion object {
        fun fromCode(code: Int): SleepStageKind = entries.firstOrNull { it.code == code } ?: SLEEPING
    }
}

data class SleepStageSegment(
    val startHourFromMidnight: Float,
    val endHourFromMidnight: Float,
    val kind: SleepStageKind
)

data class SleepNight(
    val date: LocalDate,
    val dayInitial: String,
    val startHourFromMidnight: Float,
    val endHourFromMidnight: Float,
    val durationMinutes: Int,
    val awakeMinutes: Int = 0,
    val deepMinutes: Int = 0,
    val remMinutes: Int = 0,
    val lightMinutes: Int = 0,
    val stages: List<SleepStageSegment> = emptyList()
) {
    val hasDetailedStages: Boolean
        get() = deepMinutes > 0 || remMinutes > 0 || lightMinutes > 0
}

data class RoutePoint(
    val x: Float,
    val y: Float
)

data class LastWorkout(
    val distanceKm: Double,
    val durationSeconds: Long,
    val points: List<RoutePoint>,
    val hasGpsRoute: Boolean
)

data class CalendarDayStat(
    val date: LocalDate,
    val steps: Long,
    val isPreviousMonth: Boolean,
    val isFuture: Boolean,
    val isToday: Boolean
)

data class HealthSnapshot(
    val todaySteps: Long,
    val hourlySteps: List<HourlySteps>,
    val lastNightSleepStartHour: Float?,
    val lastNightSleepEndHour: Float?,
    val sleepNights: List<SleepNight>,
    val averageSleepMinutes: Int,
    val lastWorkout: LastWorkout?,
    val monthName: String,
    val previousEarDays: List<CalendarDayStat>,
    val monthGridDays: List<CalendarDayStat>,
    val updatedAtMillis: Long,
    val isSample: Boolean
) {
    companion object {
        fun sample(today: LocalDate = LocalDate.now()): HealthSnapshot {
            val sampleHours = listOf(
                HourlySteps(8.5f, 380),
                HourlySteps(9.25f, 740),
                HourlySteps(10.0f, 460),
                HourlySteps(10.75f, 580),
                HourlySteps(11.5f, 890),
                HourlySteps(12.25f, 1280),
                HourlySteps(13.0f, 820),
                HourlySteps(13.75f, 540),
                HourlySteps(14.5f, 410),
                HourlySteps(15.25f, 640),
                HourlySteps(16.0f, 760),
                HourlySteps(16.75f, 490),
                HourlySteps(17.5f, 620),
                HourlySteps(18.25f, 880),
                HourlySteps(19.0f, 1340),
                HourlySteps(19.75f, 710),
                HourlySteps(20.5f, 420)
            )

            val nightSpecs = listOf(
                Triple(-0.08f, 7.10f, 14),
                Triple(0.18f, 7.22f, 8),
                Triple(-0.35f, 7.35f, 22),
                Triple(0.55f, 6.60f, 19),
                Triple(2.05f, 8.65f, 11),
                Triple(1.65f, 9.05f, 16),
                Triple(0.12f, 7.62f, 18)
            )
            val nights = nightSpecs.mapIndexed { index, (startH, endH, awakeM) ->
                val d = today.minusDays((6 - index).toLong())
                buildSampleNight(d, startH, endH, awakeM, index)
            }
            val avgSleep = nights.sumOf { it.durationMinutes } / nights.size

            val routePts = buildList {
                val n = 48
                for (i in 0..n) {
                    val t = i.toFloat() / n.toFloat()
                    val angle = t * (Math.PI * 2.0)
                    val x = 0.50f + 0.42f * cos(angle).toFloat() + 0.08f * sin(angle * 2.0).toFloat()
                    val y = 0.54f + 0.34f * sin(angle).toFloat() - 0.14f * cos(angle * 2.0).toFloat()
                    add(RoutePoint(x.coerceIn(0.05f, 0.95f), y.coerceIn(0.08f, 0.92f)))
                }
            }

            val firstOfMonth = today.withDayOfMonth(1)
            val mondayOfFirstWeek = firstOfMonth.minusDays((firstOfMonth.dayOfWeek.value - 1).toLong())
            val prevEar = (4 downTo 1).map { offset ->
                val d = mondayOfFirstWeek.minusDays(offset.toLong())
                val steps = when (offset) {
                    4 -> 4200L
                    3 -> 11400L
                    2 -> 10800L
                    else -> 10150L
                }
                CalendarDayStat(d, steps, isPreviousMonth = true, isFuture = false, isToday = false)
            }

            val pattern = longArrayOf(
                5200, 3400, 10900, 7400, 11800, 10500, 2600,
                7600, 11200, 7200, 4500, 10600, 12100, 7900,
                3100, 7500, 11400, 10300, 7800, 10900, 7200,
                11100, 8420
            )
            val daysInMonth = today.lengthOfMonth()
            val leadingPrev = firstOfMonth.dayOfWeek.value - 1
            val totalCells = leadingPrev + daysInMonth
            val grid = (0 until totalCells).map { idx ->
                val d = mondayOfFirstWeek.plusDays(idx.toLong())
                val isPrev = d.isBefore(firstOfMonth)
                val isFut = d.isAfter(today)
                val isTod = d == today
                val steps = when {
                    isFut -> 0L
                    isTod -> 8420L
                    else -> pattern[idx % pattern.size]
                }
                CalendarDayStat(d, steps, isPreviousMonth = isPrev, isFuture = isFut, isToday = isTod)
            }

            return HealthSnapshot(
                todaySteps = 8420L,
                hourlySteps = sampleHours,
                lastNightSleepStartHour = 0.12f,
                lastNightSleepEndHour = 7.62f,
                sleepNights = nights,
                averageSleepMinutes = avgSleep,
                lastWorkout = LastWorkout(
                    distanceKm = 5.42,
                    durationSeconds = 29 * 60 + 38,
                    points = routePts,
                    hasGpsRoute = true
                ),
                monthName = today.month.name.lowercase().replaceFirstChar { it.uppercase() },
                previousEarDays = prevEar,
                monthGridDays = grid,
                updatedAtMillis = System.currentTimeMillis(),
                isSample = true
            )
        }

        private fun buildSampleNight(
            date: LocalDate,
            startH: Float,
            endH: Float,
            awakeMinutes: Int,
            seed: Int
        ): SleepNight {
            val span = endH - startH
            val awakeH = awakeMinutes / 60f
            val weights = listOf(
                SleepStageKind.LIGHT to 0.11f,
                SleepStageKind.DEEP to (0.14f + (seed % 3) * 0.015f),
                SleepStageKind.LIGHT to 0.12f,
                SleepStageKind.REM to 0.09f,
                SleepStageKind.AWAKE to (awakeH * 0.55f / span).coerceAtLeast(0.015f),
                SleepStageKind.DEEP to 0.09f,
                SleepStageKind.LIGHT to 0.14f,
                SleepStageKind.REM to 0.11f,
                SleepStageKind.AWAKE to (awakeH * 0.45f / span).coerceAtLeast(0.012f),
                SleepStageKind.LIGHT to 0.12f,
                SleepStageKind.REM to 0.06f
            )
            val totalWeight = weights.sumOf { it.second.toDouble() }.toFloat()
            var cursor = startH
            val segments = weights.map { (kind, w) ->
                val next = (cursor + span * (w / totalWeight)).coerceAtMost(endH)
                SleepStageSegment(cursor, next, kind).also { cursor = next }
            }
            var deepM = 0
            var remM = 0
            var lightM = 0
            var actualAwakeM = 0
            for (seg in segments) {
                val mins = ((seg.endHourFromMidnight - seg.startHourFromMidnight) * 60f).toInt()
                when (seg.kind) {
                    SleepStageKind.DEEP -> deepM += mins
                    SleepStageKind.REM -> remM += mins
                    SleepStageKind.LIGHT, SleepStageKind.SLEEPING -> lightM += mins
                    SleepStageKind.AWAKE -> actualAwakeM += mins
                }
            }
            return SleepNight(
                date = date,
                dayInitial = date.dayOfWeek.name.first().toString(),
                startHourFromMidnight = startH,
                endHourFromMidnight = endH,
                durationMinutes = deepM + remM + lightM,
                awakeMinutes = actualAwakeM,
                deepMinutes = deepM,
                remMinutes = remM,
                lightMinutes = lightM,
                stages = segments
            )
        }
    }
}
