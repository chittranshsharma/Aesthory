package app.aesthory.face

import app.aesthory.profile.CoachingTone
import kotlin.math.roundToInt

enum class StyleTool(val label: String) { HAIR("Hair styling"), FRAMES("Glasses I own"), FACIAL_HAIR("Facial hair") }
data class StylePriority(val title: String, val reason: String, val action: String, val avoid: String)
data class FaceStylePlan(val headline: String, val observations: List<String>, val priorities: List<StylePriority>, val checkpoint: String)

/** Descriptive styling heuristics, not ideal-ratio thresholds or validated appearance judgments. */
fun buildFaceStylePlan(metrics: FaceMetrics, goal: PresentationGoal, tools: Set<StyleTool>, tone: CoachingTone): FaceStylePlan {
    val values = listOf(metrics.faceWidthToHeight, metrics.jawToCheekWidth, metrics.innerToOuterEyeSpan, metrics.lowerFaceShare)
    require(values.all { it.isFinite() && it > 0 } && metrics.imageLeftEyeTiltDegrees.isFinite() && metrics.imageRightEyeTiltDegrees.isFinite())
    fun percent(value: Double) = "${(value * 100).roundToInt()}%"
    val longer = metrics.faceWidthToHeight < 1.0
    val taper = metrics.jawToCheekWidth < 1.0
    val observations = listOf(
        "In this photo, cheek width is ${percent(metrics.faceWidthToHeight)} of the measured face height. ${if (longer) "The outline is taller than it is wide." else "The outline is at least as wide as it is tall."}",
        "The measured jaw contour is ${percent(metrics.jawToCheekWidth)} of cheek width. ${if (taper) "The lower outline narrows below the cheeks." else "The lower outline does not narrow below the cheeks."}",
        "The inner eye gap is ${percent(metrics.innerToOuterEyeSpan)} of the outer eye span. This describes spacing in this image, not a good or bad eye area.",
    )
    // Default chooses a reversible contrast experiment, never diagnoses a feature as needing correction.
    val direction = if (goal == PresentationGoal.DOCUMENT) {
        when {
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
    val priorities = buildList {
        if (StyleTool.HAIR in tools) add(StylePriority(
            when (direction) {
                PresentationGoal.MORE_WIDTH -> "Try width before height"
                PresentationGoal.MORE_LENGTH -> "Put the height on top"
                PresentationGoal.MORE_DEFINITION -> "Clean up the outline"
                else -> "Soften the styling, not your face"
            }, reason,
            when (direction) {
                PresentationGoal.MORE_WIDTH -> "With your current hair, compare a lower top and a little more side volume. Style it first; do not commit to a cut just for this report."
                PresentationGoal.MORE_LENGTH -> "Compare a little lift at the top with flatter sides using your current hair. Keep the change modest enough to undo."
                PresentationGoal.MORE_DEFINITION -> "Style stray hair away from the face and compare a tidy outline with your usual look. If it works, use that comparison to explain your preference to a barber."
                else -> "Try a less rigid part and a softer sweep around the face. Compare that with your usual sharper outline before changing your cut."
            }, "Skip a haircut based on a ratio alone. This check does not identify hair texture, density or growth pattern."
        ))
        if (StyleTool.FRAMES in tools) add(StylePriority(
            "Use frames as a styling test", reason,
            when (direction) {
                PresentationGoal.MORE_WIDTH -> "If you own another pair, compare a frame with a stronger horizontal line. Keep the fit comfortable; extra width should not mean slipping frames."
                PresentationGoal.SOFTER_PRESENTATION -> "Compare rounder edges with your usual frames, if you already have both. Judge the full look rather than trying to change your eye spacing."
                PresentationGoal.MORE_LENGTH -> "Compare less visually wide frames with your usual pair. Do not trade comfortable fit for a narrower look."
                else -> "Compare a more defined frame outline with your usual pair. Keep prescription and fit needs first."
            }, "Do not buy frames to correct a supposed eye-spacing defect. These measurements do not establish one."
        ))
        if (StyleTool.FACIAL_HAIR in tools) add(StylePriority(
            "Work with the beard you have",
            if (taper) "Your lower outline tapers in this image; where you leave beard volume can emphasize or soften that appearance." else "Your lower outline is relatively broad in this image; adding side volume will emphasize that appearance.",
            when (direction) {
                PresentationGoal.MORE_LENGTH -> "If you already have enough growth, compare tidier sides with a little more length at the chin. Start by styling it; avoid a large trim as your first experiment."
                PresentationGoal.MORE_WIDTH -> "If your current growth allows it, compare fuller sides with less emphasis on chin length. Do not assume this photo proves you can grow a fuller beard."
                PresentationGoal.SOFTER_PRESENTATION -> "Brush your existing facial hair into a softer outline and compare it with sharply defined edges. Keep the option that suits your preference."
                else -> "Comb your current facial hair and compare a tidier outline with your usual style. Avoid aggressively raising the neckline based on a selfie."
            }, "Skip jaw trainers, forced chewing and growth-product promises. This review does not measure bone or predict beard growth."
        ))
        if (isEmpty()) add(StylePriority("Choose a change you actually want", reason,
            "No styling options selected. Leave your appearance alone for now, or select an option above that you already use. The measurements remain available without a makeover plan.",
            "Do not turn a descriptive ratio into a defect or a shopping list."))
    }
    val ranked = when {
        direction == PresentationGoal.MORE_DEFINITION && StyleTool.FACIAL_HAIR in tools ->
            listOf(priorities.last()) + priorities.dropLast(1)
        direction == PresentationGoal.SOFTER_PRESENTATION && StyleTool.FRAMES in tools && StyleTool.HAIR in tools ->
            listOf(priorities[1], priorities[0]) + priorities.drop(2)
        else -> priorities
    }
    val headline = if (tone == CoachingTone.DIRECT) ranked.first().title
        else "Your first experiment: ${ranked.first().title.replaceFirstChar { it.lowercase() }}."
    return FaceStylePlan(headline, observations, ranked,
        if (tools.isEmpty()) "Keep this as a baseline. You can change your styling options above."
        else if (tone == CoachingTone.DIRECT) "Test the first move alone. If you prefer the original, drop it. Change three things at once and you’ll have to guess which one worked."
        else
        "Try only the first change. Save a before and after, then decide: keep it, undo it, or adjust it. Judge the full look, comfort and effort—not whether a ratio moved.")
}
