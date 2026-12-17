package app.aesthory.face

import app.aesthory.library.ReferenceEntity
import app.aesthory.profile.CoachingTone
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class ReviewIntelligenceTest {
    private val first = FaceMetrics(.75, .8, .375, .38, 5.0, 10.0)
    private fun review(second: FaceMetrics? = null, feedback: Map<StyleMove, TrialResult> = emptyMap(),
        tools: Set<StyleTool> = StyleTool.entries.toSet(), goal: PresentationGoal = PresentationGoal.DOCUMENT) =
        personalReview(FaceReview.Measured(first, goal), second, tools, CoachingTone.DIRECT, HairSetup.FLEXIBLE, feedback)

    @Test fun comparisonIgnoresMissingContoursAndMirroredEyeOrder() {
        val b = first.copy(faceWidthToHeight = .80, imageLeftEyeTiltDegrees = 10.0,
            imageRightEyeTiltDegrees = 5.0, templeToCheekWidth = .8)
        val result = compareFaces(first, b)
        assertEquals(6, result.checked)
        assertTrue(result.differences.isEmpty())
        assertEquals(1, compareFaces(first, b.copy(faceWidthToHeight = .81)).differences.size)
    }

    @Test fun conflictingAutomaticDirectionsDoNotLaunchExperiments() {
        val other = first.copy(faceWidthToHeight = 1.1)
        assertNull(review(other).priorities.first().move)
        assertNotNull(review(other, goal = PresentationGoal.MORE_WIDTH).priorities.first().move)
    }

    @Test fun preferencesRankOnlyAvailableMatchingMoves() {
        val feedback = mapOf(StyleMove.FRAMES_WIDE to TrialResult.KEEP, StyleMove.WIDTH to TrialResult.DROP)
        val plan = review(feedback = feedback)
        assertEquals(StyleMove.FRAMES_WIDE, plan.priorities.first().move)
        assertTrue(plan.checkpoint.contains(StyleMove.FRAMES_WIDE.check))
        assertFalse(plan.priorities.any { it.move == StyleMove.WIDTH })
        assertNull(review(feedback = feedback, tools = setOf(StyleTool.HAIR)).priorities.first().move)
        assertTrue(review(feedback = mapOf(StyleMove.WIDTH to TrialResult.ADJUST)).priorities.first().reason.contains("smaller"))
    }

    @Test fun freeTextAndArchivedDecisionsCannotAffectRanking() {
        val report = ReferenceEntity("report:123:id:WIDTH", "Review", "Drop")
        val decision = trialFeedback(report, TrialResult.KEEP, LocalDate.of(2026,12,17))
        assertEquals(TrialResult.KEEP, trialPreferences(listOf(report, decision))[StyleMove.WIDTH])
        assertTrue(trialPreferences(listOf(report, decision.copy(archived = true))).isEmpty())
        assertTrue(trialPreferences(listOf(decision.copy(content = "Drop everything"))).isEmpty())
    }
}
