package app.aesthory.progress

import app.aesthory.data.HistoricalSchedule
import app.aesthory.routines.CompletionStatus
import java.time.LocalDate
import kotlin.math.roundToInt

data class ProgressWindow(val start: LocalDate, val end: LocalDate, val records: WeekReview,
    val matched: Int, val due: Int, val knownFrom: LocalDate, val perfect: Int,
    val bestRun: Int, val pattern: String?) {
    val partialHistory get() = knownFrom > start
    val insight get() = "$perfect fully completed days. Best streak: $bestRun scheduled days." +
        (pattern?.let { " $it" } ?: "")
    val rate = if (due == 0) null else (100.0 * matched / due).roundToInt()
    fun summary() = "$start to $end: ${records.completed} done, ${records.partial} partial, " +
        "${records.skipped} skipped, ${records.days} active days. " +
        (records.recordedSeconds?.let { "${it.toLong()} seconds logged. " } ?: "") +
        (if (partialHistory) "Schedule history starts $knownFrom. " else "") +
        (rate?.let { "$matched/$due due actions done ($it%). $insight" }
            ?: "No known due actions.")
}

fun compareProgress(today: LocalDate, days: Int, history: List<HistoricalSchedule>,
    logs: List<WeeklyLog>): List<ProgressWindow> {
    require(days == 7 || days == 28)
    val latest = logs.groupBy { it.habitId to it.dateDay }.mapValues { (_, rows) -> rows.maxBy { it.id } }
    val baseline = history.filter { it.baseline }.maxOfOrNull { it.effectiveDay }
    val changes = history.groupBy { it.habitId }.mapValues { (_, rows) ->
        rows.sortedBy { it.effectiveDay }.map { it.effectiveDay to if (it.enabled) it.schedule.toDomain() else null }
    }
    return List(2) { index ->
        val end = today.minusDays(days.toLong() * index)
        val start = end.minusDays(days - 1L)
        var due = 0
        var matched = 0
        val knownFrom = maxOf(start, baseline?.let(LocalDate::ofEpochDay) ?: start)
        var perfect = 0
        var run = 0
        var best = 0
        val incomplete = mutableListOf<java.time.DayOfWeek>()
        repeat(days) { offset ->
            val day = start.plusDays(offset.toLong())
            if (day < knownFrom) return@repeat
            var scheduled = 0
            var done = 0
            val epoch = day.toEpochDay()
            changes.forEach { (id, rows) ->
                val pos = rows.binarySearchBy(epoch) { it.first }
                val schedule = rows.getOrNull(if (pos >= 0) pos else -pos - 2)?.second
                if (schedule?.isDueOn(day) == true) {
                    scheduled++
                    if (latest[id to epoch]?.status == CompletionStatus.DONE) done++
                }
            }
            due += scheduled
            matched += done
            if (scheduled > 0 && scheduled == done) {
                perfect++
                run++
                best = maxOf(run, best)
            } else if (scheduled > 0 && day < today) {
                run = 0
                incomplete += day.dayOfWeek
            }
        }
        val pattern = if (incomplete.distinct().size == 7) null else incomplete.groupingBy { it }.eachCount().maxByOrNull { it.value }
            ?.takeIf { it.value >= 2 }?.let {
                val weekday = it.key.name.lowercase().replaceFirstChar { c -> c.uppercase() }
                "${it.value} ${weekday}s had unfinished actions. Try a shorter version that day."
            }
        ProgressWindow(start, end, reviewWeek(logs, start, end), matched, due, knownFrom, perfect, best, pattern)
    }
}

fun List<ProgressWindow>.takeaway(): String {
    val current = first()
    val before = last()
    val change = if (!current.partialHistory && !before.partialHistory && current.rate != null && before.rate != null) current.rate - before.rate else null
    return when {
        current.knownFrom > current.end -> "Your saved check-ins are here. Schedule history starts later."
        current.due == 0 -> "No scheduled actions in this period. Try a longer view or another routine."
        current.records.days == 0 -> "No activity logged yet. Check off one action in Today to get started."
        current.pattern != null -> "One weekday keeps coming up. See your pattern below."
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
    appendLine("Compare rates only when both schedules cover the full period. Rest days do not break streaks.")
}
