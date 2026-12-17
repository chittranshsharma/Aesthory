package app.aesthory.coaching

import app.aesthory.face.*
import app.aesthory.library.ReferenceEntity
import app.aesthory.routines.*
import java.time.LocalDate
import java.util.UUID

data class Exchange(val mode: CoachMode, val question: String, val answer: String)

fun Exchange.note(day: LocalDate) = ReferenceEntity(
    "chat:${mode.name}:${System.currentTimeMillis()}:${UUID.randomUUID()}",
    "${mode.displayName} · ${question.take(70)}", question + "\n\nCoach reply\n" + answer,
    sourceDay = day.toEpochDay()
)

fun ReferenceEntity.exchange(mode: CoachMode): Exchange? {
    if (archived || !id.startsWith("chat:${mode.name}:")) return null
    val parts = content.split("\n\nCoach reply\n", limit = 2)
    if (parts.size != 2 || parts.any { it.isBlank() } || parts[0].length > 2000 || parts[1].length > 12500) return null
    return Exchange(mode, parts[0], parts[1])
}

fun transformationPlan(start: LocalDate, days: Int, minutes: Int, focus: Set<CoachMode>): RoutinePack {
    require(days in listOf(30, 60, 90) && minutes in listOf(5, 10, 15) && focus.isNotEmpty())
    val end = start.plusDays(days - 1L)
    val choices = StarterRoutines.all.filter { it.focus in focus }
    val actions = mutableListOf<PackHabit>()
    var remaining = minutes
    // Give each selected focus a first step before adding second steps.
    for (index in 0..1) for (routine in choices) {
        val step = routine.steps.getOrNull(index) ?: continue
        if (step.minutes > remaining || (index > 0 && actions.none { it.category == routine.focus.displayName })) continue
        remaining -= step.minutes
        actions += PackHabit(step.title, routine.focus.displayName, step.instructions, step.minutes,
            HabitSchedule(start, endDate = end), TrackingSettings())
    }
    actions += PackHabit("Review my week", "Review",
        "Open Weekly review & targets. Pick one thing to keep and one thing to change. Record your observation in a dated library note.",
        null, HabitSchedule(start.plusDays(6), Recurrence.EveryNDays(7), end), TrackingSettings())
    return RoutinePack("$days-day plan · $minutes min", actions)
}

fun styleReport(review: FaceReview.Measured, plan: FaceStylePlan, goal: String, reply: String?, day: LocalDate) =
    ReferenceEntity("report:${System.currentTimeMillis()}:${UUID.randomUUID()}:${plan.priorities.first().move?.name ?: "BASELINE"}", "Style review · $goal",
        buildString {
            appendLine(plan.headline)
            appendLine(plan.observations.joinToString("\n"))
            plan.priorities.forEach { appendLine("\n${it.title}\n${it.reason}\n${it.action}\n${it.avoid}") }
            appendLine(plan.checkpoint)
            val m = review.metrics
            appendLine("\nPhoto measurements · MediaPipe v1 · styling rules 0.15")
            appendLine("Width / height: ${m.faceWidthToHeight}\nJaw / cheeks: ${m.jawToCheekWidth}")
            appendLine("Inner / outer eye span: ${m.innerToOuterEyeSpan}\nLower face: ${m.lowerFaceShare}")
            appendLine("Eye slopes (left / right, degrees): ${m.imageLeftEyeTiltDegrees} / ${m.imageRightEyeTiltDegrees}")
            appendLine("These estimates depend on the camera and pose.")
            if (reply != null) append("\nGroq opinion · prompt v3\n$reply")
        }, sourceDay = day.toEpochDay())

fun ReferenceEntity.matchesReview(draft: ReferenceEntity): Boolean =
    !archived && id.startsWith("report:") && sourceDay == draft.sourceDay && title == draft.title &&
        app.aesthory.face.reportMove(id) == app.aesthory.face.reportMove(draft.id) &&
        (content == draft.content || content.startsWith(draft.content + "\n\n") &&
            content.substring(draft.content.length + 2).lineSequence().first().endsWith(" · Follow-up"))
