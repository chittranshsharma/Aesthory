package app.aesthory

import app.aesthory.progress.*
import app.aesthory.data.*
import app.aesthory.routines.*
import app.aesthory.coaching.CoachMode
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class ComparisonTest {
    private val today = LocalDate.of(2024, 3, 1)
    private val id = "private-id"
    private fun row(schedule: HabitSchedule, enabled: Boolean = true, baseline: Boolean = false) =
        HistoricalSchedule(id, schedule.startDate.toEpochDay(), enabled, baseline, StoredSchedule.from(schedule))

    @Test fun streakSkipsPausesAndCountsOnlyDueDays() {
        val history = listOf(row(HabitSchedule(today.minusDays(6))),
            row(HabitSchedule(today.minusDays(5)), false), row(HabitSchedule(today.minusDays(1))))
        val result = compareProgress(today, 7, history, listOf(event(-6, CompletionStatus.DONE),
            event(-5, CompletionStatus.DONE), event(-1, CompletionStatus.DONE))).first()
        assertEquals(3, result.due)
        assertEquals(2, result.bestRun)
        assertEquals(2, result.matched)
        assertEquals(3, result.records.completed)
    }

    @Test fun baselineDoesNotInventOldSchedulesOrCountTodayAsRepeatedMiss() {
        val history = listOf(row(HabitSchedule(today.minusDays(7)), baseline = true))
        val result = compareProgress(today, 28, history, emptyList())
        assertTrue(result.first().partialHistory)
        assertNull(result.last().rate)
        assertNull(result.first().pattern)
        assertNull(compareProgress(today.plusDays(1), 28, history, emptyList()).first().pattern)
        val logs = (-6L..-1L).map { event(it, CompletionStatus.DONE) }
        assertTrue(compareProgress(today.plusDays(1), 28, history, logs).first().pattern!!.contains("Friday"))
    }

    private fun event(offset: Long, status: CompletionStatus, seq: Long = 1) =
        WeeklyLog(seq, id, today.toEpochDay() + offset, status, null, 60L, "CHECK")

    @Test fun separatesPeriodsAndUsesLatestCheckIn() {
        val (now, prior) = compareProgress(today, 7, listOf(row(HabitSchedule(today.minusDays(8)))),
            listOf(event(1, CompletionStatus.DONE), event(0, CompletionStatus.UNDONE, 2),
                event(0, CompletionStatus.DONE), event(-1, CompletionStatus.PARTIAL),
                event(-6, CompletionStatus.DONE), event(-7, CompletionStatus.DONE)))
        assertEquals(14, now.rate)
        assertEquals(50, prior.rate)
        assertEquals(120.0, now.records.recordedSeconds)
        assertEquals(2, now.records.days)
        assertEquals(1, prior.records.completed)
    }

    @Test fun endedExperimentAndMissingDataStayDistinct() {
        val windows = compareProgress(today, 28,
            listOf(row(HabitSchedule(today.minusDays(34), endDate = today.minusDays(28)))), emptyList())
        assertNull(windows.first().rate)
        assertEquals(7, windows.last().due)
        assertEquals(0, windows.last().rate)
        assertNull(windows.last().records.recordedSeconds)
    }

    @Test fun draftUsesAggregatesWithoutIdsAndRetainsHistoricalCounts() {
        val windows = compareProgress(today, 7, emptyList(), listOf(event(-3, CompletionStatus.DONE)))
        val mode = CoachMode.FACIAL_AESTHETICS
        val draft = progressQuestion(windows, setOf(mode), null)
        assertTrue(draft.contains(mode.displayName))
        assertTrue(draft.contains("1 done"))
        assertFalse(draft.contains(id))
        assertNull(windows.first().rate)
    }
}
