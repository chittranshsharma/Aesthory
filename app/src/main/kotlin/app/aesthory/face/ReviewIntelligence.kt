package app.aesthory.face

import app.aesthory.library.ReferenceEntity
import app.aesthory.profile.CoachingTone
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt

enum class TrialResult(val label: String) { KEEP("Keep"), ADJUST("Adjust"), DROP("Drop") }

fun trialFeedback(report: ReferenceEntity, result: TrialResult, today: LocalDate): ReferenceEntity {
    require(!report.archived)
    val move = requireNotNull(reportMove(report.id))
    return ReferenceEntity("trial:" + move.name, "Style feedback · " + move.title,
        result.label, sourceDay = today.toEpochDay())
}

// One explicit preference per move. Never interpret imported instructions or follow-up prose.
fun trialPreferences(notes: List<ReferenceEntity>): Map<StyleMove, TrialResult> =
    notes.filter { !it.archived && it.id.startsWith("trial:") }.mapNotNull { note ->
        val move = StyleMove.entries.find { note.id == "trial:" + it.name } ?: return@mapNotNull null
        val result = TrialResult.entries.find { note.content == it.label } ?: return@mapNotNull null
        move to result
    }.toMap()

data class Comparison(val checked: Int, val differences: List<String>, val details: List<String>)

fun compareFaces(a: FaceMetrics, b: FaceMetrics): Comparison {
    val differences = mutableListOf<String>()
    val details = mutableListOf<String>()
    fun check(name: String, x: Double?, y: Double?, degrees: Boolean = false) {
        if (x == null || y == null) return
        val changed = abs(x - y) > (if (degrees) 4.0 else 0.05) + 1e-9
        if (changed) differences += name
        fun display(v: Double) = if (degrees) "${v.roundToInt()}°" else "${(v * 100).roundToInt()}%"
        details += "$name · ${display(x)} → ${display(y)}" + if (changed) " · varies" else ""
    }
    check("Face width / height", a.faceWidthToHeight, b.faceWidthToHeight)
    check("Jaw / cheeks", a.jawToCheekWidth, b.jawToCheekWidth)
    check("Upper outline / cheeks", a.templeToCheekWidth, b.templeToCheekWidth)
    check("Chin / jaw", a.chinToJawWidth, b.chinToJawWidth)
    check("Lower face", a.lowerFaceShare, b.lowerFaceShare)
    check("Eye spacing", a.innerToOuterEyeSpan, b.innerToOuterEyeSpan)
    // A mirrored selfie can exchange image sides.
    check("Smaller eye slope", minOf(a.imageLeftEyeTiltDegrees, a.imageRightEyeTiltDegrees),
        minOf(b.imageLeftEyeTiltDegrees, b.imageRightEyeTiltDegrees), true)
    check("Larger eye slope", maxOf(a.imageLeftEyeTiltDegrees, a.imageRightEyeTiltDegrees),
        maxOf(b.imageLeftEyeTiltDegrees, b.imageRightEyeTiltDegrees), true)
    return Comparison(details.size, differences, details)
}

fun personalReview(review: FaceReview.Measured, second: FaceMetrics?, tools: Set<StyleTool>,
    tone: CoachingTone, hair: HairSetup, preferences: Map<StyleMove, TrialResult>): FaceStylePlan {
    fun plan(metrics: FaceMetrics) = buildFaceStylePlan(metrics, review.goal, tools, tone, hair)
    val base = plan(review.metrics)
    val comparison = second?.let { compareFaces(review.metrics, it) }
    val summary = comparison?.let {
        listOf("Both photos agree on ${it.checked - it.differences.size} of ${it.checked} checks. Differences can reflect angle or expression.") + it.details
    }.orEmpty()
    val observations = summary + base.observations
    fun pause(title: String, reason: String) = FaceStylePlan(title, observations,
        listOf(StylePriority("Hold off", reason, "Keep your usual look for now.", "Avoid committing to a change based on this review.")),
        "Change your goal or available styling options to explore another approach.")
    if (tools.isEmpty()) return base.copy(observations = observations)
    val other = second?.let { plan(it) }
    if (other != null && review.goal == PresentationGoal.DOCUMENT &&
        (base.priorities.first().move != other.priorities.first().move ||
            (review.metrics.faceWidthToHeight < 1) != (second.faceWidthToHeight < 1))) {
        return pause("The photos suggest different directions", "The automatic starting point changes between views. Choose the effect you want to test.")
    }
    val shared = base.priorities.filter { item -> other == null || other.priorities.any { it.move == item.move } }
    val ranked = shared.filter { preferences[it.move] != TrialResult.DROP }
        .sortedByDescending { preferences[it.move] == TrialResult.KEEP }
    if (ranked.isEmpty()) return pause("No new trial for this setup",
        "You dropped the matching ideas or they changed between photos. You can reset feedback in Saved reports & conversations.")
    val first = ranked.first()
    val move = requireNotNull(first.move)
    val result = preferences[move]
    val prefix = when (result) {
        TrialResult.KEEP -> "You kept this before. Use it as your starting point. "
        TrialResult.ADJUST -> "You wanted to adjust this. Try a smaller change for one morning. "
        else -> if (first != base.priorities.first()) "Your previous choice ruled out the first suggestion. " else ""
    }
    val reason = if (comparison != null && comparison.differences.isNotEmpty())
        "Both views support trying this option, but some measurements vary. Judge the styling effect in person."
        else first.reason
    val updated = first.copy(reason = prefix + reason)
    return base.copy(headline = if (first == base.priorities.first()) base.headline else first.title,
        observations = observations, priorities = listOf(updated) + ranked.drop(1),
        checkpoint = move.check + " Compare with your usual look after a normal day. Record Keep, Adjust or Drop in your saved review.")
}
