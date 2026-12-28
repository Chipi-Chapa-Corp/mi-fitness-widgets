package dev.kitkat.s5widgets.data

import androidx.health.connect.client.records.SleepSessionRecord
import dev.kitkat.s5widgets.model.SleepNight
import dev.kitkat.s5widgets.model.SleepStageKind
import dev.kitkat.s5widgets.model.SleepStageSegment
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

data class RawSleepStage(
    val startTime: Instant,
    val endTime: Instant,
    val kind: SleepStageKind
)

data class RawSleepSession(
    val startTime: Instant,
    val endTime: Instant,
    val stages: List<RawSleepStage>
)

object SleepAnalyzer {

    private const val MIN_PRIMARY_NIGHT_MINUTES = 90L
    private const val MIN_CLUSTER_FRAGMENT_MINUTES = 20L
    private const val MAX_NIGHT_SPLIT_GAP_MINUTES = 180L
    private const val MIN_UNCLASSIFIED_GAP_SECONDS = 60L

    fun fromRecord(record: SleepSessionRecord): RawSleepSession = RawSleepSession(
        startTime = record.startTime,
        endTime = record.endTime,
        stages = record.stages.map { stage ->
            RawSleepStage(
                startTime = stage.startTime,
                endTime = stage.endTime,
                kind = mapHealthConnectStage(stage.stage)
            )
        }
    )

    fun mapHealthConnectStage(stageType: Int): SleepStageKind = when (stageType) {
        SleepSessionRecord.STAGE_TYPE_AWAKE,
        SleepSessionRecord.STAGE_TYPE_AWAKE_IN_BED,
        SleepSessionRecord.STAGE_TYPE_OUT_OF_BED -> SleepStageKind.AWAKE
        SleepSessionRecord.STAGE_TYPE_REM -> SleepStageKind.REM
        SleepSessionRecord.STAGE_TYPE_LIGHT -> SleepStageKind.LIGHT
        SleepSessionRecord.STAGE_TYPE_DEEP -> SleepStageKind.DEEP
        else -> SleepStageKind.SLEEPING
    }

    fun analyzeNights(
        sessions: List<RawSleepSession>,
        today: LocalDate,
        zone: ZoneId,
        days: Int = 7
    ): List<SleepNight> {
        val valid = sessions.filter { it.endTime.isAfter(it.startTime) }
        val byWakeDate = valid.groupBy { it.endTime.atZone(zone).toLocalDate() }

        return ((days - 1) downTo 0).mapNotNull { offset ->
            val date = today.minusDays(offset.toLong())
            val daySessions = byWakeDate[date] ?: return@mapNotNull null
            buildNight(date, daySessions, zone)
        }
    }

    fun buildNight(
        wakeDate: LocalDate,
        sessions: List<RawSleepSession>,
        zone: ZoneId
    ): SleepNight? {
        val primary = sessions
            .filter { Duration.between(it.startTime, it.endTime).toMinutes() >= MIN_PRIMARY_NIGHT_MINUTES }
            .maxByOrNull { Duration.between(it.startTime, it.endTime).seconds }
            ?: return null

        val cluster = mutableListOf(primary)
        var clusterStart = primary.startTime
        var clusterEnd = primary.endTime

        val candidates = sessions
            .filter { it !== primary && Duration.between(it.startTime, it.endTime).toMinutes() >= MIN_CLUSTER_FRAGMENT_MINUTES }
            .sortedBy { it.startTime }

        var expanded = true
        while (expanded) {
            expanded = false
            for (cand in candidates) {
                if (cand in cluster) continue
                val gapBefore = Duration.between(cand.endTime, clusterStart).toMinutes()
                val gapAfter = Duration.between(clusterEnd, cand.startTime).toMinutes()
                val overlaps = !cand.endTime.isBefore(clusterStart) && !cand.startTime.isAfter(clusterEnd)
                if (overlaps || (gapBefore in 0..MAX_NIGHT_SPLIT_GAP_MINUTES) || (gapAfter in 0..MAX_NIGHT_SPLIT_GAP_MINUTES)) {
                    cluster.add(cand)
                    if (cand.startTime.isBefore(clusterStart)) clusterStart = cand.startTime
                    if (cand.endTime.isAfter(clusterEnd)) clusterEnd = cand.endTime
                    expanded = true
                }
            }
        }

        val sortedCluster = cluster.sortedBy { it.startTime }
        val combinedIntervals = mutableListOf<RawSleepStage>()

        for (i in sortedCluster.indices) {
            val session = sortedCluster[i]
            combinedIntervals.addAll(normalizeSessionStages(session))
            if (i + 1 < sortedCluster.size) {
                val next = sortedCluster[i + 1]
                if (next.startTime.isAfter(session.endTime)) {
                    combinedIntervals.add(RawSleepStage(session.endTime, next.startTime, SleepStageKind.AWAKE))
                }
            }
        }

        val disjoint = resolveOverlaps(combinedIntervals)
        val merged = mergeAdjacentSameKind(disjoint)

        var awakeSec = 0L
        var deepSec = 0L
        var remSec = 0L
        var lightSec = 0L
        var genericSleepSec = 0L

        for (seg in merged) {
            val sec = Duration.between(seg.startTime, seg.endTime).seconds.coerceAtLeast(0L)
            when (seg.kind) {
                SleepStageKind.AWAKE -> awakeSec += sec
                SleepStageKind.DEEP -> deepSec += sec
                SleepStageKind.REM -> remSec += sec
                SleepStageKind.LIGHT -> lightSec += sec
                SleepStageKind.SLEEPING -> genericSleepSec += sec
            }
        }

        val asleepSec = deepSec + remSec + lightSec + genericSleepSec
        val asleepMinutes = (asleepSec / 60.0).roundToInt()
        val awakeMinutes = (awakeSec / 60.0).roundToInt()
        val deepMinutes = (deepSec / 60.0).roundToInt()
        val remMinutes = (remSec / 60.0).roundToInt()
        val lightMinutes = (lightSec / 60.0).roundToInt()

        val midnight = wakeDate.atStartOfDay(zone).toInstant()
        fun toHour(instant: Instant): Float = Duration.between(midnight, instant).seconds / 3600f

        val stageSegments = merged.map {
            SleepStageSegment(
                startHourFromMidnight = toHour(it.startTime),
                endHourFromMidnight = toHour(it.endTime),
                kind = it.kind
            )
        }

        return SleepNight(
            date = wakeDate,
            dayInitial = wakeDate.dayOfWeek.name.first().toString(),
            startHourFromMidnight = toHour(clusterStart),
            endHourFromMidnight = toHour(clusterEnd),
            durationMinutes = asleepMinutes,
            awakeMinutes = awakeMinutes,
            deepMinutes = deepMinutes,
            remMinutes = remMinutes,
            lightMinutes = lightMinutes,
            stages = stageSegments
        )
    }

    private fun normalizeSessionStages(session: RawSleepSession): List<RawSleepStage> {
        val clamped = session.stages.mapNotNull { st ->
            val s = if (st.startTime.isBefore(session.startTime)) session.startTime else st.startTime
            val e = if (st.endTime.isAfter(session.endTime)) session.endTime else st.endTime
            if (e.isAfter(s)) RawSleepStage(s, e, st.kind) else null
        }
        if (clamped.isEmpty()) {
            return listOf(RawSleepStage(session.startTime, session.endTime, SleepStageKind.SLEEPING))
        }

        val hasSleepStages = clamped.any { !it.kind.isAwake }
        val disjoint = resolveOverlaps(clamped)
        val gapKind = if (hasSleepStages) SleepStageKind.AWAKE else SleepStageKind.SLEEPING

        val filled = mutableListOf<RawSleepStage>()
        var cursor = session.startTime
        for (seg in disjoint) {
            if (Duration.between(cursor, seg.startTime).seconds >= MIN_UNCLASSIFIED_GAP_SECONDS) {
                filled.add(RawSleepStage(cursor, seg.startTime, gapKind))
            }
            filled.add(seg)
            if (seg.endTime.isAfter(cursor)) cursor = seg.endTime
        }
        if (Duration.between(cursor, session.endTime).seconds >= MIN_UNCLASSIFIED_GAP_SECONDS) {
            filled.add(RawSleepStage(cursor, session.endTime, gapKind))
        }
        return filled
    }

    private fun stagePriority(kind: SleepStageKind): Int = when (kind) {
        SleepStageKind.AWAKE -> 3
        SleepStageKind.DEEP, SleepStageKind.REM, SleepStageKind.LIGHT -> 2
        SleepStageKind.SLEEPING -> 1
    }

    private fun resolveOverlaps(intervals: List<RawSleepStage>): List<RawSleepStage> {
        if (intervals.size <= 1) return intervals
        val points = intervals
            .flatMap { listOf(it.startTime, it.endTime) }
            .distinct()
            .sorted()
        val result = mutableListOf<RawSleepStage>()
        for (i in 0 until points.lastIndex) {
            val s = points[i]
            val e = points[i + 1]
            if (!e.isAfter(s)) continue
            var best: RawSleepStage? = null
            var bestPrio = -1
            for (iv in intervals) {
                if (!iv.startTime.isAfter(s) && !iv.endTime.isBefore(e)) {
                    val prio = stagePriority(iv.kind)
                    if (prio > bestPrio) {
                        bestPrio = prio
                        best = iv
                    }
                }
            }
            if (best != null) {
                result.add(RawSleepStage(s, e, best.kind))
            }
        }
        return result
    }

    private fun mergeAdjacentSameKind(intervals: List<RawSleepStage>): List<RawSleepStage> {
        if (intervals.size <= 1) return intervals
        val merged = mutableListOf(intervals.first())
        for (i in 1 until intervals.size) {
            val cur = intervals[i]
            val prev = merged.last()
            if (prev.kind == cur.kind && Duration.between(prev.endTime, cur.startTime).seconds <= 1L) {
                merged[merged.lastIndex] = prev.copy(endTime = cur.endTime)
            } else {
                merged.add(cur)
            }
        }
        return merged
    }
}
