package dev.kitkat.s5widgets.data

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseRouteResult
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.request.AggregateGroupByDurationRequest
import androidx.health.connect.client.request.AggregateGroupByPeriodRequest
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import dev.kitkat.s5widgets.model.CalendarDayStat
import dev.kitkat.s5widgets.model.HealthSnapshot
import dev.kitkat.s5widgets.model.HourlySteps
import dev.kitkat.s5widgets.model.LastWorkout
import dev.kitkat.s5widgets.model.RoutePoint
import dev.kitkat.s5widgets.model.SleepNight
import org.json.JSONArray
import org.json.JSONObject
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.Period
import java.time.ZoneId
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min

class HealthRepository(private val context: Context) {

    private val cachePrefs = context.getSharedPreferences("s5_health_cache", Context.MODE_PRIVATE)

    companion object {
        val REQUIRED_PERMISSIONS: Set<String> = setOf(
            HealthPermission.getReadPermission(StepsRecord::class),
            HealthPermission.getReadPermission(SleepSessionRecord::class),
            HealthPermission.getReadPermission(ExerciseSessionRecord::class),
            HealthPermission.getReadPermission(DistanceRecord::class)
        )

        val ALL_PERMISSIONS: Set<String> = REQUIRED_PERMISSIONS + setOf(
            HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND,
            "android.permission.health.READ_EXERCISE_ROUTE"
        )
    }

    fun sdkStatus(): Int = HealthConnectClient.getSdkStatus(context)

    fun isAvailable(): Boolean = sdkStatus() == HealthConnectClient.SDK_AVAILABLE

    suspend fun hasCorePermissions(): Boolean {
        if (!isAvailable()) return false
        val granted = HealthConnectClient.getOrCreate(context).permissionController.getGrantedPermissions()
        return granted.containsAll(REQUIRED_PERMISSIONS)
    }

    suspend fun hasBackgroundPermission(): Boolean {
        if (!isAvailable()) return false
        val granted = HealthConnectClient.getOrCreate(context).permissionController.getGrantedPermissions()
        return granted.contains(HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND)
    }

    suspend fun refreshFromHealthConnect(): HealthSnapshot? {
        if (!isAvailable()) return null
        val client = HealthConnectClient.getOrCreate(context)
        val granted = client.permissionController.getGrantedPermissions()
        if (!granted.containsAll(REQUIRED_PERMISSIONS)) return null

        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val nowInstant = Instant.now()
        val startOfToday = today.atStartOfDay(zone).toInstant()

        val todaySteps = readTodayTotalSteps(client, startOfToday, nowInstant)
        val hourlySteps = readHourlySteps(client, startOfToday, nowInstant, zone)
        val sleepNights = readRecentSleep(client, today, zone)
        val lastNight = sleepNights.lastOrNull()
        val avgSleep = if (sleepNights.isEmpty()) 0 else sleepNights.sumOf { it.durationMinutes } / sleepNights.size
        val lastWorkout = readLastWorkout(client, nowInstant)

        val firstOfMonth = today.withDayOfMonth(1)
        val mondayOfFirstWeek = firstOfMonth.minusDays((firstOfMonth.dayOfWeek.value - 1).toLong())
        val earliestDate = mondayOfFirstWeek.minusDays(4)
        val dailyStepsMap = readDailyStepsMap(client, earliestDate, today)

        val prevEar = (4 downTo 1).map { offset ->
            val d = mondayOfFirstWeek.minusDays(offset.toLong())
            CalendarDayStat(d, dailyStepsMap[d] ?: 0L, isPreviousMonth = true, isFuture = false, isToday = false)
        }

        val leadingPrev = firstOfMonth.dayOfWeek.value - 1
        val totalCells = leadingPrev + today.lengthOfMonth()
        val grid = (0 until totalCells).map { idx ->
            val d = mondayOfFirstWeek.plusDays(idx.toLong())
            val isPrev = d.isBefore(firstOfMonth)
            val isFut = d.isAfter(today)
            val isTod = d == today
            val steps = if (isTod) max(todaySteps, dailyStepsMap[d] ?: 0L) else (dailyStepsMap[d] ?: 0L)
            CalendarDayStat(d, steps, isPreviousMonth = isPrev, isFuture = isFut, isToday = isTod)
        }

        val snapshot = HealthSnapshot(
            todaySteps = todaySteps,
            hourlySteps = hourlySteps,
            lastNightSleepStartHour = lastNight?.startHourFromMidnight,
            lastNightSleepEndHour = lastNight?.endHourFromMidnight,
            sleepNights = sleepNights,
            averageSleepMinutes = avgSleep,
            lastWorkout = lastWorkout,
            monthName = today.month.name.lowercase().replaceFirstChar { it.uppercase() },
            previousEarDays = prevEar,
            monthGridDays = grid,
            updatedAtMillis = System.currentTimeMillis(),
            isSample = false
        )
        saveCache(snapshot)
        return snapshot
    }

    private suspend fun readTodayTotalSteps(
        client: HealthConnectClient,
        start: Instant,
        end: Instant
    ): Long {
        if (!end.isAfter(start)) return 0L
        val response = client.aggregate(
            AggregateRequest(
                metrics = setOf(StepsRecord.COUNT_TOTAL),
                timeRangeFilter = TimeRangeFilter.between(start, end)
            )
        )
        return response[StepsRecord.COUNT_TOTAL] ?: 0L
    }

    private suspend fun readHourlySteps(
        client: HealthConnectClient,
        start: Instant,
        end: Instant,
        zone: ZoneId
    ): List<HourlySteps> {
        if (!end.isAfter(start)) return emptyList()
        val buckets = client.aggregateGroupByDuration(
            AggregateGroupByDurationRequest(
                metrics = setOf(StepsRecord.COUNT_TOTAL),
                timeRangeFilter = TimeRangeFilter.between(start, end),
                timeRangeSlicer = Duration.ofMinutes(45)
            )
        )
        return buckets.mapNotNull { b ->
            val count = b.result[StepsRecord.COUNT_TOTAL] ?: 0L
            if (count <= 0L) return@mapNotNull null
            val mid = b.startTime.plusSeconds(22 * 60 + 30).atZone(zone)
            val hourFloat = mid.hour + mid.minute / 60f
            HourlySteps(hourFloat, count)
        }
    }

    private suspend fun readRecentSleep(
        client: HealthConnectClient,
        today: LocalDate,
        zone: ZoneId
    ): List<SleepNight> {
        val start = today.minusDays(8).atStartOfDay(zone).toInstant()
        val end = Instant.now()
        val response = client.readRecords(
            ReadRecordsRequest(
                recordType = SleepSessionRecord::class,
                timeRangeFilter = TimeRangeFilter.between(start, end)
            )
        )
        val byWakeDate = mutableMapOf<LocalDate, SleepSessionRecord>()
        for (rec in response.records) {
            val wakeLocal = rec.endTime.atZone(zone)
            val wakeDate = wakeLocal.toLocalDate()
            val existing = byWakeDate[wakeDate]
            val dur = Duration.between(rec.startTime, rec.endTime).toMinutes()
            val prevDur = existing?.let { Duration.between(it.startTime, it.endTime).toMinutes() } ?: -1L
            if (dur > prevDur && dur >= 90L) {
                byWakeDate[wakeDate] = rec
            }
        }

        return (6 downTo 0).mapNotNull { offset ->
            val d = today.minusDays(offset.toLong())
            val rec = byWakeDate[d] ?: return@mapNotNull null
            val startZ = rec.startTime.atZone(zone)
            val endZ = rec.endTime.atZone(zone)
            val midnight = d.atStartOfDay(zone).toInstant()
            val startHours = Duration.between(midnight, startZ.toInstant()).toMinutes() / 60f
            val endHours = Duration.between(midnight, endZ.toInstant()).toMinutes() / 60f
            val durMins = Duration.between(rec.startTime, rec.endTime).toMinutes().toInt()
            SleepNight(
                date = d,
                dayInitial = d.dayOfWeek.name.first().toString(),
                startHourFromMidnight = startHours,
                endHourFromMidnight = endHours,
                durationMinutes = durMins
            )
        }
    }

    private suspend fun readLastWorkout(
        client: HealthConnectClient,
        now: Instant
    ): LastWorkout? {
        val start = now.minus(Duration.ofDays(30))
        val response = client.readRecords(
            ReadRecordsRequest(
                recordType = ExerciseSessionRecord::class,
                timeRangeFilter = TimeRangeFilter.between(start, now)
            )
        )
        val latest = response.records.maxByOrNull { it.endTime } ?: return null
        val durationSec = max(1L, Duration.between(latest.startTime, latest.endTime).seconds)

        val distResponse = client.aggregate(
            AggregateRequest(
                metrics = setOf(DistanceRecord.DISTANCE_TOTAL),
                timeRangeFilter = TimeRangeFilter.between(latest.startTime, latest.endTime)
            )
        )
        val distKm = distResponse[DistanceRecord.DISTANCE_TOTAL]?.inKilometers ?: 0.0

        val rawRoute = when (val routeRes = latest.exerciseRouteResult) {
            is ExerciseRouteResult.Data -> routeRes.exerciseRoute.route
            else -> emptyList()
        }

        val normalized = if (rawRoute.size >= 2) {
            normalizeGpsPoints(rawRoute.map { it.latitude to it.longitude })
        } else {
            emptyList()
        }

        return LastWorkout(
            distanceKm = distKm,
            durationSeconds = durationSec,
            points = normalized,
            hasGpsRoute = normalized.size >= 2
        )
    }

    private fun normalizeGpsPoints(latLon: List<Pair<Double, Double>>): List<RoutePoint> {
        val step = max(1, latLon.size / 120)
        val sampled = latLon.filterIndexed { idx, _ -> idx % step == 0 || idx == latLon.lastIndex }
        val midLatRad = Math.toRadians(sampled.map { it.first }.average())
        val cosLat = cos(midLatRad).coerceAtLeast(0.1)

        val xs = sampled.map { it.second * cosLat }
        val ys = sampled.map { -it.first }

        val minX = xs.min()
        val maxX = xs.max()
        val minY = ys.min()
        val maxY = ys.max()
        val span = max(maxX - minX, maxY - minY).coerceAtLeast(1e-6)
        val padX = (span - (maxX - minX)) / 2.0
        val padY = (span - (maxY - minY)) / 2.0

        return xs.indices.map { i ->
            val nx = ((xs[i] - minX + padX) / span).toFloat()
            val ny = ((ys[i] - minY + padY) / span).toFloat()
            RoutePoint(
                x = 0.08f + nx * 0.84f,
                y = 0.08f + ny * 0.84f
            )
        }
    }

    private suspend fun readDailyStepsMap(
        client: HealthConnectClient,
        startDate: LocalDate,
        endDate: LocalDate
    ): Map<LocalDate, Long> {
        val startLdt = startDate.atStartOfDay()
        val endLdt = endDate.plusDays(1).atStartOfDay()
        val grouped = client.aggregateGroupByPeriod(
            AggregateGroupByPeriodRequest(
                metrics = setOf(StepsRecord.COUNT_TOTAL),
                timeRangeFilter = TimeRangeFilter.between(startLdt, endLdt),
                timeRangeSlicer = Period.ofDays(1)
            )
        )
        return buildMap {
            for (bucket in grouped) {
                val steps = bucket.result[StepsRecord.COUNT_TOTAL] ?: 0L
                put(bucket.startTime.toLocalDate(), steps)
            }
        }
    }

    fun loadCached(): HealthSnapshot? {
        val raw = cachePrefs.getString("snapshot_json", null) ?: return null
        return try {
            decodeSnapshot(JSONObject(raw))
        } catch (_: Exception) {
            null
        }
    }

    private fun saveCache(s: HealthSnapshot) {
        val json = JSONObject().apply {
            put("todaySteps", s.todaySteps)
            put("hourlySteps", JSONArray().apply {
                s.hourlySteps.forEach { h ->
                    put(JSONObject().put("h", h.hourFloat.toDouble()).put("s", h.steps))
                }
            })
            if (s.lastNightSleepStartHour != null) put("lastStart", s.lastNightSleepStartHour.toDouble())
            if (s.lastNightSleepEndHour != null) put("lastEnd", s.lastNightSleepEndHour.toDouble())
            put("sleepNights", JSONArray().apply {
                s.sleepNights.forEach { n ->
                    put(
                        JSONObject()
                            .put("d", n.date.toString())
                            .put("i", n.dayInitial)
                            .put("s", n.startHourFromMidnight.toDouble())
                            .put("e", n.endHourFromMidnight.toDouble())
                            .put("m", n.durationMinutes)
                    )
                }
            })
            put("avgSleep", s.averageSleepMinutes)
            s.lastWorkout?.let { w ->
                put("workout", JSONObject().apply {
                    put("km", w.distanceKm)
                    put("sec", w.durationSeconds)
                    put("gps", w.hasGpsRoute)
                    put("pts", JSONArray().apply {
                        w.points.forEach { p ->
                            put(JSONObject().put("x", p.x.toDouble()).put("y", p.y.toDouble()))
                        }
                    })
                })
            }
            put("monthName", s.monthName)
            put("prevEar", encodeDays(s.previousEarDays))
            put("monthGrid", encodeDays(s.monthGridDays))
            put("updatedAt", s.updatedAtMillis)
        }
        cachePrefs.edit().putString("snapshot_json", json.toString()).apply()
    }

    private fun encodeDays(days: List<CalendarDayStat>): JSONArray = JSONArray().apply {
        days.forEach { d ->
            put(
                JSONObject()
                    .put("d", d.date.toString())
                    .put("s", d.steps)
                    .put("p", d.isPreviousMonth)
                    .put("f", d.isFuture)
                    .put("t", d.isToday)
            )
        }
    }

    private fun decodeDays(arr: JSONArray): List<CalendarDayStat> = (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        CalendarDayStat(
            date = LocalDate.parse(o.getString("d")),
            steps = o.getLong("s"),
            isPreviousMonth = o.getBoolean("p"),
            isFuture = o.getBoolean("f"),
            isToday = o.getBoolean("t")
        )
    }

    private fun decodeSnapshot(o: JSONObject): HealthSnapshot {
        val hoursArr = o.getJSONArray("hourlySteps")
        val hours = (0 until hoursArr.length()).map { i ->
            val h = hoursArr.getJSONObject(i)
            HourlySteps(h.getDouble("h").toFloat(), h.getLong("s"))
        }
        val nightsArr = o.getJSONArray("sleepNights")
        val nights = (0 until nightsArr.length()).map { i ->
            val n = nightsArr.getJSONObject(i)
            SleepNight(
                date = LocalDate.parse(n.getString("d")),
                dayInitial = n.getString("i"),
                startHourFromMidnight = n.getDouble("s").toFloat(),
                endHourFromMidnight = n.getDouble("e").toFloat(),
                durationMinutes = n.getInt("m")
            )
        }
        val workout = if (o.has("workout")) {
            val w = o.getJSONObject("workout")
            val ptsArr = w.getJSONArray("pts")
            val pts = (0 until ptsArr.length()).map { i ->
                val p = ptsArr.getJSONObject(i)
                RoutePoint(p.getDouble("x").toFloat(), p.getDouble("y").toFloat())
            }
            LastWorkout(w.getDouble("km"), w.getLong("sec"), pts, w.getBoolean("gps"))
        } else null

        return HealthSnapshot(
            todaySteps = o.getLong("todaySteps"),
            hourlySteps = hours,
            lastNightSleepStartHour = if (o.has("lastStart")) o.getDouble("lastStart").toFloat() else null,
            lastNightSleepEndHour = if (o.has("lastEnd")) o.getDouble("lastEnd").toFloat() else null,
            sleepNights = nights,
            averageSleepMinutes = o.getInt("avgSleep"),
            lastWorkout = workout,
            monthName = o.getString("monthName"),
            previousEarDays = decodeDays(o.getJSONArray("prevEar")),
            monthGridDays = decodeDays(o.getJSONArray("monthGrid")),
            updatedAtMillis = o.getLong("updatedAt"),
            isSample = false
        )
    }
}
