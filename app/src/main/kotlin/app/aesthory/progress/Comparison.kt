package app.aesthory.progress

import app.aesthory.routines.HabitSchedule
import app.aesthory.routines.CompletionStatus
import java.time.LocalDate
import kotlin.math.roundToInt

data class ProgressWindow(val start: LocalDate, val end: LocalDate, val records: WeekReview,
    val matched: Int, val due: Int) {
    val rate = if (due == 0) null else (100.0 * matched / due).roundToInt()
    fun summary() = "$start to $end: ${records.completed} done, ${records.partial} partial, " +
        "${records.skipped} skipped, ${records.days} active days. " +
        (records.recordedSeconds?.let { "${it.toLong()} seconds logged. " } ?: "") +
        (rate?.let { "$matched/$due due actions done ($it%, estimated from current schedule)." }
            ?: "No actions due on current schedule.")
}

fun compareProgress(today: LocalDate, days: Int, schedules: Map<String, HabitSchedule>,
    logs: List<WeeklyLog>): List<ProgressWindow> {
    require(days == 7 || days == 28)
    val latest = logs.groupBy { it.habitId to it.dateDay }.mapValues { (_, rows) -> rows.maxBy { it.id } }
    return List(2) { index ->
        val end = today.minusDays(days.toLong() * index)
        val start = end.minusDays(days - 1L)
        var due = 0
        var matched = 0
        repeat(days) { offset ->
            val day = start.plusDays(offset.toLong())
            schedules.forEach { (id, schedule) ->
                if (schedule.isDueOn(day)) {
                    due++
                    if (latest[id to day.toEpochDay()]?.status == CompletionStatus.DONE) matched++
                }
            }
        }
        ProgressWindow(start, end, reviewWeek(logs, start, end), matched, due)
    }
}

fun List<ProgressWindow>.takeaway(): String {
    val current = first()
    val before = last()
    val change = if (current.rate != null && before.rate != null) current.rate - before.rate else null
    return when {
        current.due == 0 -> "No scheduled actions in this period. Try a longer view or another routine."
        current.records.days == 0 -> "No activity logged yet. Check off one action in Today to get started."
        change == null -> "Your first baseline is taking shape. Keep the same schedule for another period."
        change < 0 -> "Down ${-change} percentage points. Try shortening one step before adding more."
        change > 0 -> "Up $change percentage points. Keep the same routine and see if it sticks."
        else -> "Steady at ${current.rate}%. Compare how much time the routine took."
    }
}

fun progressQuestion(windows: List<ProgressWindow>, focus: Set<app.aesthory.coaching.CoachMode>,
    tone: app.aesthory.profile.CoachingTone?) = buildString {
    appendLine("Review this routine. Compare check-ins, cite one number and suggest one realistic change for next week with a way to measure it. Today is incomplete. Missing logs do not prove missed actions or physical changes.")
    if (focus.isNotEmpty()) appendLine("My goals: " + focus.joinToString { it.displayName })
    if (tone != null) appendLine("Preferred tone: $tone")
    windows.forEach { appendLine(it.summary()) }
}
