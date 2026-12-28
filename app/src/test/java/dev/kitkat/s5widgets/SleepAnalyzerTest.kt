package dev.kitkat.s5widgets

import androidx.health.connect.client.records.SleepSessionRecord
import dev.kitkat.s5widgets.data.RawSleepSession
import dev.kitkat.s5widgets.data.RawSleepStage
import dev.kitkat.s5widgets.data.SleepAnalyzer
import dev.kitkat.s5widgets.model.SleepStageKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.random.Random

class SleepAnalyzerTest {

    private val zone = ZoneId.of("Europe/Prague")
    private val wakeDate = LocalDate.of(2026, 12, 28)

    private fun at(dayOffset: Long, hour: Int, minute: Int) =
        LocalDateTime.of(wakeDate.plusDays(dayOffset), java.time.LocalTime.of(hour, minute))
            .atZone(zone)
            .toInstant()

    @Test
    fun excludesAllAwakeStageTypesFromNetDuration() {
        assertEquals(SleepStageKind.AWAKE, SleepAnalyzer.mapHealthConnectStage(SleepSessionRecord.STAGE_TYPE_AWAKE))
        assertEquals(SleepStageKind.AWAKE, SleepAnalyzer.mapHealthConnectStage(SleepSessionRecord.STAGE_TYPE_AWAKE_IN_BED))
        assertEquals(SleepStageKind.AWAKE, SleepAnalyzer.mapHealthConnectStage(SleepSessionRecord.STAGE_TYPE_OUT_OF_BED))
        assertEquals(SleepStageKind.DEEP, SleepAnalyzer.mapHealthConnectStage(SleepSessionRecord.STAGE_TYPE_DEEP))
        assertEquals(SleepStageKind.REM, SleepAnalyzer.mapHealthConnectStage(SleepSessionRecord.STAGE_TYPE_REM))
        assertEquals(SleepStageKind.LIGHT, SleepAnalyzer.mapHealthConnectStage(SleepSessionRecord.STAGE_TYPE_LIGHT))

        val session = RawSleepSession(
            startTime = at(0, 0, 0),
            endTime = at(0, 8, 0),
            stages = listOf(
                RawSleepStage(at(0, 0, 0), at(0, 1, 0), SleepStageKind.LIGHT),
                RawSleepStage(at(0, 1, 0), at(0, 2, 30), SleepStageKind.DEEP),
                RawSleepStage(at(0, 2, 30), at(0, 2, 50), SleepStageKind.AWAKE),
                RawSleepStage(at(0, 2, 50), at(0, 4, 30), SleepStageKind.LIGHT),
                RawSleepStage(at(0, 4, 30), at(0, 6, 0), SleepStageKind.REM),
                RawSleepStage(at(0, 6, 0), at(0, 6, 15), SleepStageKind.AWAKE),
                RawSleepStage(at(0, 6, 15), at(0, 8, 0), SleepStageKind.LIGHT)
            )
        )

        val night = SleepAnalyzer.buildNight(wakeDate, listOf(session), zone)
        assertNotNull(night)
        assertEquals(445, night!!.durationMinutes)
        assertEquals(35, night.awakeMinutes)
        assertEquals(90, night.deepMinutes)
        assertEquals(90, night.remMinutes)
        assertEquals(265, night.lightMinutes)
        assertTrue(night.hasDetailedStages)
    }

    @Test
    fun overlappingAwakeInsideGenericSleepingIsExcludedWithoutDoubleCount() {
        val session = RawSleepSession(
            startTime = at(0, 0, 0),
            endTime = at(0, 7, 0),
            stages = listOf(
                RawSleepStage(at(0, 0, 0), at(0, 7, 0), SleepStageKind.SLEEPING),
                RawSleepStage(at(0, 3, 0), at(0, 3, 25), SleepStageKind.AWAKE),
                RawSleepStage(at(0, 1, 0), at(0, 2, 0), SleepStageKind.DEEP)
            )
        )

        val night = SleepAnalyzer.buildNight(wakeDate, listOf(session), zone)!!
        assertEquals(395, night.durationMinutes)
        assertEquals(25, night.awakeMinutes)
        assertEquals(60, night.deepMinutes)
    }

    @Test
    fun splitNightSessionsMergeWithAwakeGapButIgnoreDaytimeNap() {
        val part1 = RawSleepSession(
            startTime = at(-1, 23, 30),
            endTime = at(0, 3, 0),
            stages = listOf(RawSleepStage(at(-1, 23, 30), at(0, 3, 0), SleepStageKind.LIGHT))
        )
        val part2 = RawSleepSession(
            startTime = at(0, 3, 30),
            endTime = at(0, 7, 0),
            stages = listOf(RawSleepStage(at(0, 3, 30), at(0, 7, 0), SleepStageKind.REM))
        )
        val afternoonNap = RawSleepSession(
            startTime = at(0, 14, 0),
            endTime = at(0, 14, 45),
            stages = emptyList()
        )

        val night = SleepAnalyzer.buildNight(wakeDate, listOf(part1, part2, afternoonNap), zone)!!
        assertEquals(420, night.durationMinutes)
        assertEquals(30, night.awakeMinutes)
        assertEquals(-0.5f, night.startHourFromMidnight, 0.01f)
        assertEquals(7.0f, night.endHourFromMidnight, 0.01f)
    }

    @Test
    fun awakeOnlySparseStagesSubtractFromSessionSpan() {
        val session = RawSleepSession(
            startTime = at(0, 0, 0),
            endTime = at(0, 7, 30),
            stages = listOf(
                RawSleepStage(at(0, 2, 0), at(0, 2, 20), SleepStageKind.AWAKE),
                RawSleepStage(at(0, 5, 0), at(0, 5, 10), SleepStageKind.AWAKE)
            )
        )

        val night = SleepAnalyzer.buildNight(wakeDate, listOf(session), zone)!!
        assertEquals(420, night.durationMinutes)
        assertEquals(30, night.awakeMinutes)
    }

    @Test
    fun randomStagePartitionsPreserveDisjointnessAndTimeConservation() {
        val rng = Random(42)
        val kinds = SleepStageKind.entries
        repeat(50) {
            val start = at(0, 0, 0)
            val spanMin = 300 + rng.nextInt(240)
            val end = start.plusSeconds(spanMin * 60L)
            val stageCount = 1 + rng.nextInt(25)
            val stages = List(stageCount) {
                val a = rng.nextInt(spanMin)
                val b = (a + 1 + rng.nextInt(45)).coerceAtMost(spanMin)
                RawSleepStage(
                    start.plusSeconds(a * 60L),
                    start.plusSeconds(b * 60L),
                    kinds[rng.nextInt(kinds.size)]
                )
            }
            val night = SleepAnalyzer.buildNight(wakeDate, listOf(RawSleepSession(start, end, stages)), zone)!!
            assertTrue(
                "duration + awake must match span ($spanMin): got ${night.durationMinutes} + ${night.awakeMinutes}",
                kotlin.math.abs((night.durationMinutes + night.awakeMinutes) - spanMin) <= 1
            )
            for (i in 1 until night.stages.size) {
                assertTrue(
                    "stages must be strictly ordered and non-overlapping",
                    night.stages[i].startHourFromMidnight >= night.stages[i - 1].endHourFromMidnight - 1e-4f
                )
            }
        }
    }
}
