package app.aesthory.face

import app.aesthory.profile.CoachingTone
import kotlin.math.roundToInt

enum class StyleTool(val label: String) { HAIR("Hair styling"), FRAMES("Glasses I own"), FACIAL_HAIR("Facial hair") }
data class StylePriority(val title: String, val reason: String, val action: String, val avoid: String, val move: StyleMove? = null)
data class FaceStylePlan(val headline: String, val observations: List<String>, val priorities: List<StylePriority>, val checkpoint: String)

/** Descriptive styling heuristics, not ideal-ratio thresholds or validated appearance judgments. */
fun buildFaceStylePlan(metrics: FaceMetrics, goal: PresentationGoal, tools: Set<StyleTool>, tone: CoachingTone, hair: HairSetup = HairSetup.FLEXIBLE): FaceStylePlan {
    val values = listOf(metrics.faceWidthToHeight, metrics.jawToCheekWidth, metrics.innerToOuterEyeSpan, metrics.lowerFaceShare)
    require(values.all { it.isFinite() && it > 0 } && metrics.imageLeftEyeTiltDegrees.isFinite() && metrics.imageRightEyeTiltDegrees.isFinite())
    fun percent(value: Double) = "${(value * 100).roundToInt()}%"
    val longer = metrics.faceWidthToHeight < 1.0
    val taper = metrics.jawToCheekWidth < 1.0
    val observations = listOfNotNull(
        "In this photo, cheek width is ${percent(metrics.faceWidthToHeight)} of the measured face height. ${if (longer) "The outline is taller than it is wide." else "The outline is at least as wide as it is tall."}",
        "The measured jaw contour is ${percent(metrics.jawToCheekWidth)} of cheek width. ${if (taper) "The lower outline narrows below the cheeks." else "The lower outline does not narrow below the cheeks."}",
        "The inner eye gap is ${percent(metrics.innerToOuterEyeSpan)} of the outer eye span. This is a spacing measurement only.",
        metrics.templeToCheekWidth?.let { "The upper outline near the temples spans ${percent(it)} of cheek width." },
        metrics.chinToJawWidth?.let { "The lower contour near the chin spans ${percent(it)} of jaw width." },
        "The base of the nose to the chin spans ${percent(metrics.lowerFaceShare)} of measured height.",
        if (kotlin.math.abs(metrics.imageLeftEyeTiltDegrees - metrics.imageRightEyeTiltDegrees) >= 4.0)
            "The two eye lines differ in this image. Pose and expression can shift them, so avoid trying to match one side to the other."
        else "Both eye lines have a similar slope in this image.",
    )
    // Default chooses a reversible contrast experiment, never diagnoses a feature as needing correction.
    val direction = if (goal == PresentationGoal.DOCUMENT) {
        when {
            longer && (metrics.templeToCheekWidth ?: 1.0) < 0.85 && StyleTool.HAIR in tools -> PresentationGoal.MORE_WIDTH
            longer && 1 - metrics.jawToCheekWidth > 1 - metrics.faceWidthToHeight + 0.05 ->
                PresentationGoal.MORE_DEFINITION
            longer -> PresentationGoal.MORE_WIDTH
            else -> PresentationGoal.MORE_LENGTH
        }
    } else goal
    val reason = when (direction) {
        PresentationGoal.MORE_LENGTH -> if (longer) "Your outline already reads taller than wide. More height will emphasize that, not balance it; choose this only if that is the effect you want." else "Your measured outline reads wider than tall. Adding visual height is a useful contrast to test against your current style."
        PresentationGoal.MORE_WIDTH -> if (longer) "Your outline reads taller than wide. Horizontal styling is a useful contrast to test before adding more height." else "Your outline already reads wider than tall. More side volume will emphasize that; choose it deliberately."
        PresentationGoal.MORE_DEFINITION -> if (taper) "Your jaw contour already narrows below your cheeks. Test a cleaner outline first; adding width at the sides creates a different effect." else "Your jaw contour does not narrow below your cheeks in this photo. Test cleaner edges before adding more volume around the jaw."
        PresentationGoal.SOFTER_PRESENTATION -> if (taper) "Your lower outline narrows below the cheeks. A softer styling outline can change the framing without pretending to alter that anatomy." else "Your lower outline keeps its width below the cheeks. Softer styling can change the framing without trying to shrink your jaw."
        PresentationGoal.DOCUMENT -> error("Document goal must resolve to a styling experiment")
    }
    val hairMove = when {
        hair == HairSetup.SHORT -> if (direction == PresentationGoal.MORE_LENGTH || direction == PresentationGoal.MORE_DEFINITION)
            StyleMove.CROP_LIFT else StyleMove.SHORT
        hair == HairSetup.FRINGE && direction == PresentationGoal.MORE_WIDTH -> StyleMove.FLAT
        hair == HairSetup.FRINGE && direction == PresentationGoal.MORE_LENGTH -> StyleMove.FRINGE
        hair == HairSetup.VOLUME && direction == PresentationGoal.MORE_WIDTH -> StyleMove.LOWER
        direction == PresentationGoal.MORE_WIDTH -> StyleMove.WIDTH
        direction == PresentationGoal.MORE_LENGTH -> StyleMove.LIFT
        direction == PresentationGoal.MORE_DEFINITION -> StyleMove.TUCK
        else -> StyleMove.SOFT
    }
    val frames = when (direction) {
        PresentationGoal.MORE_WIDTH -> StyleMove.FRAMES_WIDE
        PresentationGoal.MORE_LENGTH -> StyleMove.FRAMES_LIGHT
        PresentationGoal.SOFTER_PRESENTATION -> StyleMove.FRAMES_ROUND
        else -> StyleMove.FRAMES_BOLD
    }
    val beard = when (direction) {
        PresentationGoal.MORE_LENGTH -> StyleMove.BEARD_LONG
        PresentationGoal.MORE_WIDTH -> StyleMove.BEARD_WIDE
        PresentationGoal.SOFTER_PRESENTATION -> StyleMove.BEARD_SOFT
        else -> StyleMove.BEARD_TIDY
    }
    val lowerEmphasis = taper && (metrics.lowerFaceShare > 0.4 || (metrics.chinToJawWidth ?: 1.0) < 0.55)
    val priorities = buildList {
        fun offer(tool: StyleTool, move: StyleMove, weight: Int, why: String, skip: String) {
            if (tool in tools) add(weight to StylePriority(move.title, why, move.step, skip, move))
        }
        val hairWeight = when {
            hair == HairSetup.SHORT -> 1
            hair == HairSetup.VOLUME && direction == PresentationGoal.MORE_WIDTH -> 6
            hair == HairSetup.VOLUME && direction == PresentationGoal.MORE_LENGTH -> 2
            else -> 4
        }
        offer(StyleTool.HAIR, hairMove, hairWeight, reason + when (hair) {
            HairSetup.SHORT -> " A short crop limits how much you can shift the outline."
            HairSetup.FRINGE -> " The front edge is one line you can change without cutting."
            HairSetup.VOLUME -> " You already have height on top."
            else -> if (hairMove == StyleMove.WIDTH && (metrics.templeToCheekWidth ?: 1.0) < 0.85)
                " The upper contour is narrower than your cheeks, so test fullness near the temples first." else ""
        }, "Keep the cut unchanged while you test this.")
        offer(StyleTool.FRAMES, frames, if (frames == StyleMove.FRAMES_ROUND) 6 else 3,
            reason + " The rim changes the line across your eyes immediately.",
            "Skip this if you only have one suitable pair. No purchase needed.")
        val beardWeight = when {
            beard == StyleMove.BEARD_TIDY -> 7
            beard == StyleMove.BEARD_WIDE && lowerEmphasis -> 5
            else -> 2
        }
        offer(StyleTool.FACIAL_HAIR, beard, beardWeight,
            "Your jaw measures ${percent(metrics.jawToCheekWidth)} of cheek width here. " +
                "The nose base to chin spans ${percent(metrics.lowerFaceShare)} of face height. " +
                if (beard == StyleMove.BEARD_WIDE) "Side fullness adds width without extra chin length." else reason,
            "Keep the trimmer away until you know which shape you prefer.")
    }
    val ranked = priorities.sortedByDescending { it.first }.map { it.second }.ifEmpty {
        listOf(StylePriority("Your baseline", "You selected measurements only.",
            "No styling options selected. Choose an option above if you want an experiment.",
            "There is no need to buy anything."))
    }
    val headline = if (tone == CoachingTone.DIRECT || tools.isEmpty()) ranked.first().title
        else "First, ${ranked.first().title.replaceFirstChar { it.lowercase() }}."
    val checkpoint = ranked.first().move?.let {
        it.check + " Compare with your usual look after a normal day. Keep it only if you prefer it and can repeat it comfortably."
    } ?: "Keep this as a baseline."
    return FaceStylePlan(headline, observations, ranked, checkpoint)
}
