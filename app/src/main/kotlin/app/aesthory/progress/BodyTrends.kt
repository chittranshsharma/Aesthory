package app.aesthory.progress

import app.aesthory.data.MeasurementEntity
import app.aesthory.profile.BodyMeasurements
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

enum class BodyMetric(val label: String, val unit: String, val read: (BodyMeasurements) -> Double?) {
    WEIGHT("Weight", "kg", BodyMeasurements::weightKg),
    WAIST("Waist", "cm", BodyMeasurements::waistCm),
    CHEST("Chest", "cm", BodyMeasurements::chestCm),
    SHOULDERS("Shoulders", "cm", BodyMeasurements::shoulderCircumferenceCm),
    ARM("Upper arm", "cm", BodyMeasurements::upperArmCm),
    THIGH("Thigh", "cm", BodyMeasurements::thighCm),
    FAT("Body fat", "%", BodyMeasurements::bodyFatPercent),
    HEIGHT("Height", "cm", BodyMeasurements::heightCm);

    fun entry(value: Double) = when (this) {
        WEIGHT -> BodyMeasurements(weightKg = value)
        WAIST -> BodyMeasurements(waistCm = value)
        CHEST -> BodyMeasurements(chestCm = value)
        SHOULDERS -> BodyMeasurements(shoulderCircumferenceCm = value)
        ARM -> BodyMeasurements(upperArmCm = value)
        THIGH -> BodyMeasurements(thighCm = value)
        FAT -> BodyMeasurements(bodyFatPercent = value)
        HEIGHT -> BodyMeasurements(heightCm = value)
    }
}

data class Reading(val date: LocalDate, val value: Double)

fun bodyTrend(rows: List<MeasurementEntity>, metric: BodyMetric, today: LocalDate,
    days: Int?, zone: ZoneId): List<Reading> {
    require(days == null || days > 0)
    val start = days?.let { today.minusDays(it - 1L) }
    val daily = sortedMapOf<LocalDate, MeasurementEntity>()
    val order = compareBy<MeasurementEntity> { it.recordedAtMillis }.thenBy { it.id }
    for (row in rows) {
        if (metric.read(row.values) == null) continue
        val day = Instant.ofEpochMilli(row.recordedAtMillis).atZone(zone).toLocalDate()
        if (day > today || (start != null && day < start)) continue
        val old = daily[day]
        if (old == null || order.compare(row, old) > 0) daily[day] = row
    }
    return daily.map { (day, row) -> Reading(day, requireNotNull(metric.read(row.values))) }
}

fun measurementTime(day: LocalDate, now: Instant, zone: ZoneId): Long {
    val today = now.atZone(zone).toLocalDate()
    require(day <= today)
    return if (day == today) now.toEpochMilli()
    else day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1
}

fun photoReadings(rows: List<MeasurementEntity>, photos: List<ProgressPhoto>, zone: ZoneId): List<String> {
    val (first, last) = comparisonPair(photos)
    if (first.day == last.day || first.area != PhotoArea.BODY) return emptyList()
    val end = LocalDate.ofEpochDay(last.day)
    val start = LocalDate.ofEpochDay(first.day)
    return BodyMetric.entries.mapNotNull { metric ->
        val readings = bodyTrend(rows, metric, end, null, zone)
        val before = readings.find { it.date == start } ?: return@mapNotNull null
        val after = readings.find { it.date == end } ?: return@mapNotNull null
        "${metric.label} · ${before.value} → ${after.value} ${metric.unit}"
    }
}
