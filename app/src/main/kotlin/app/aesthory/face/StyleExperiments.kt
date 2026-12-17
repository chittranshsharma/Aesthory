package app.aesthory.face

import app.aesthory.profile.CoachingTone

enum class HairSetup(val label: String) {
    FLEXIBLE("I can shape it"), SHORT("Very short"), FRINGE("I wear a fringe"), VOLUME("Already high on top")
}

// Only these public instructions can cross into a shareable routine. Never parse report prose.
enum class StyleMove(val title: String, val step: String, val check: String) {
    LOWER("Take down the height", "Dampen the top and comb it diagonally instead of straight up. Leave both sides alone.", "Does the top draw less attention without falling into your eyes?"),
    WIDTH("Try width before height", "Keep the top as usual. Loosen just the hair above both ears with your fingertips.", "Do the sides look fuller without hiding the cheek line?"),
    LIFT("Put the height on top", "Lift the roots at the front with your fingers and leave the sides alone.", "Does the added height suit you once the hair settles?"),
    TUCK("Clean up the outline", "Sweep the hair off one temple, then the other. Keep the top at its usual height.", "Can you see the cheek outline more clearly without exposing more forehead than you want?"),
    SOFT("Break up the part", "Use your fingers to loosen the part and let one section curve toward the temple.", "Does the softer edge stay in place without constant fixing?"),
    FRINGE("Change the fringe line", "Sweep the front diagonally to show a little more forehead. Keep the sides unchanged.", "Does the diagonal opening give the extra height you wanted?"),
    FLAT("Keep the fringe low", "Brush the fringe forward into a loose horizontal line just clear of your eyes.", "Does the lower edge give you the wider look without blocking your view?"),
    SHORT("Test the front edge", "If the front moves, brush just that edge forward with damp fingertips. Otherwise leave it alone.", "If there is no visible difference, skip this test and keep your usual look."),
    CROP_LIFT("Lift just the front", "If the front moves, brush just the tips upward. Leave the sides as they are.", "If the tips spring back, skip this test. No cut needed."),
    FRAMES_WIDE("Try a horizontal line with frames", "Compare your usual glasses with a pair you own that has a straighter top rim.", "Does the rim add width while keeping your eyes clear and the fit comfortable?"),
    FRAMES_ROUND("Soften the outline with frames", "Swap your usual glasses for a rounder pair you already own. Keep your hair the same.", "Do the curves soften the overall outline while keeping the fit comfortable?"),
    FRAMES_BOLD("Define the eyes with frames", "Try a more visible upper rim from a pair you already own. Keep your usual hairstyle.", "Do the rims frame your eyes without hiding your brows?"),
    FRAMES_LIGHT("Reduce the width of the frames", "Compare with a pair you own that has lighter outer corners. Keep the same prescription and a comfortable fit.", "Do the outer edges draw less attention?"),
    BEARD_TIDY("Define the jaw outline", "Comb existing facial hair down along the jaw, then smooth the edges with your hands. Leave the neckline alone.", "Does the jaw edge read more clearly without making the chin look longer?"),
    BEARD_WIDE("Keep fullness at the sides", "Brush existing facial hair slightly outward at the jaw corners. Keep chin length unchanged.", "Do the corners look fuller without covering the cheek line?"),
    BEARD_LONG("Shift fullness to the chin", "Comb existing facial hair down at the chin and smooth the sides by hand.", "Does the extra length at the chin suit the full outline?"),
    BEARD_SOFT("Soften the beard edge", "Brush existing facial hair along its natural growth instead of pressing it into a sharp corner.", "Does the softer edge hold through the day?")
}

fun reportMove(id: String): StyleMove? = if (id.startsWith("report:"))
    StyleMove.entries.find { it.name == id.substringAfterLast(':') } else null

fun visionQuestion(review: FaceReview.Measured, goal: String, tools: Set<StyleTool>, tone: CoachingTone,
    hair: HairSetup): String {
    val plan = buildFaceStylePlan(review.metrics, review.goal, tools, tone, hair)
    return buildString {
        append("Goal: $goal. Tone: $tone. Local 2D estimates: ${review.metrics}. ")
        if (tools.isEmpty()) append("Observations only. No styling suggestions.")
        else {
            append("Available: " + tools.joinToString { it.label } + ". ")
            if (StyleTool.HAIR in tools) append("Hair: ${hair.label}. ")
            append("Local proposal: ${plan.priorities.first().action} ")
            append("Check it against visible styling. Give one concrete reason to keep or replace it and one way to judge the result. Use only available options.")
        }
    }
}
