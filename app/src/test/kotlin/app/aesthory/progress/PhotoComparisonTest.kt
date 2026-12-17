package app.aesthory.progress

import java.util.UUID
import app.aesthory.data.MeasurementEntity
import java.time.*
import org.junit.Assert.*
import org.junit.Test

class PhotoComparisonTest {
    private val zone = ZoneId.of("America/New_York")
    private val today = LocalDate.of(2026, 3, 9)
    private val now = today.atTime(12, 0).atZone(zone).toInstant()
    private fun row(offset: Long, id: Long, value: Double, metric: BodyMetric = BodyMetric.WEIGHT) =
        MeasurementEntity(id, recordedAtMillis = measurementTime(today.plusDays(offset), now, zone), values = metric.entry(value))

    @Test fun dailyValuesHandleDstCorrectionsAndPartialRows() {
        val rows = listOf(row(-1, 3, 70.0), row(-1, 2, 69.0), row(-1, 4, 80.0, BodyMetric.WAIST),
            row(-30, 1, 71.0), row(-29, 5, 72.0))
        assertEquals(listOf(Reading(today.minusDays(29), 72.0), Reading(today.minusDays(1), 70.0)),
            bodyTrend(rows, BodyMetric.WEIGHT, today, 30, zone))
        assertEquals(80.0, bodyTrend(rows, BodyMetric.WAIST, today, null, zone).single().value, 0.0)
        assertTrue(runCatching { row(1, 1, 70.0) }.isFailure)
    }

    @Test fun photoValuesRequireBothExactDatesAndBodyArea() {
        val a = photo(today.minusDays(2).toEpochDay(), PhotoArea.BODY)
        val b = photo(today.toEpochDay(), PhotoArea.BODY)
        val rows = listOf(row(-2, 1, 70.0), row(0, 2, 71.0), row(-1, 3, 72.0, BodyMetric.WAIST))
        val text = photoReadings(rows, listOf(b, a), zone).single()
        assertTrue(text.indexOf("70.0") >= 0 && text.indexOf("71.0") > text.indexOf("70.0"))
        assertTrue(photoReadings(rows, listOf(a, b).map { it.copy(area = PhotoArea.FACE) }, zone).isEmpty())
        assertTrue(photoReadings(rows, listOf(a, b.copy(day = a.day)), zone).isEmpty())
        assertTrue(photoReadings(rows.drop(1), listOf(a, b), zone).isEmpty())
    }

    @Test fun everyMetricRoundTripsWithoutFillingOtherFields() {
        BodyMetric.entries.forEach { metric ->
            val values = metric.entry(19.5)
            assertEquals(listOf(19.5), BodyMetric.entries.mapNotNull { it.read(values) })
            assertEquals(19.5, metric.read(values)!!, 0.0)
        }
        assertTrue(runCatching { BodyMetric.FAT.entry(100.0) }.isFailure)
    }

    @Test fun quickCompareSkipsDeletedAndUnmatchedViews() {
        val photos = listOf(photo(10), photo(30), photo(20), photo(40, view = PhotoView.LEFT),
            photo(50).copy(deletedAtMillis = 100))
        assertEquals(listOf(20L, 30L), latestPhotoPair(photos).map { it.day })
        assertTrue(latestPhotoPair(photos.takeLast(3)).isEmpty())
    }

    private fun photo(day: Long, area: PhotoArea = PhotoArea.FACE, view: PhotoView = PhotoView.FRONT) = ProgressPhoto(
        UUID.randomUUID().toString(), day = day, createdAtMillis = day, area = area, view = view, note = "", fileKey = UUID.randomUUID().toString(), sha256 = "a".repeat(64), byteCount = 10, width = 100, height = 100)
    @Test fun `matching pair sorts earlier and later and excludes deleted photos`() {
        val early = photo(10); val late = photo(20)
        assertEquals(listOf(early, late), comparisonPair(listOf(late, early)))
        assertTrue(runCatching { comparisonPair(listOf(early, late.copy(deletedAtMillis = 1))) }.isFailure)
        assertTrue(runCatching { comparisonPair(listOf(early, early)) }.isFailure)
    }
    @Test fun `comparison needs matching area and view and keys cannot contain paths`() {
        assertTrue(runCatching { comparisonPair(listOf(photo(10), photo(20, PhotoArea.BODY))) }.isFailure)
        assertTrue(runCatching { comparisonPair(listOf(photo(10), photo(20, view = PhotoView.LEFT))) }.isFailure)
        assertFalse(validPhotoKey("../outside"))
        assertTrue(runCatching { photo(10).copy(fileKey = "../../outside") }.isFailure)
    }
}
