package app.aesthory.face

import app.aesthory.profile.CoachingTone
import org.junit.Assert.*
import org.junit.Test

class FaceStylePlanTest {
    @Test fun `jaw contrast and available tools change the first experiment`() {
        val tools = StyleTool.entries.toSet()
        val tapered = plan(measured.copy(jawToCheekWidth = 0.62), tools = tools)
        assertNotEquals(plan(tools = tools).priorities.first().action, tapered.priorities.first().action)
        assertTrue(tapered.priorities.first().action.contains("facial hair"))
        assertEquals(3, tapered.priorities.distinct().size)
        assertTrue(plan(goal = PresentationGoal.SOFTER_PRESENTATION, tools = tools).priorities.first().title.contains("frames"))
    }
    private val measured = FaceMetrics(0.75, 0.8, 0.375, 0.4, 5.0, 6.0)
    private fun plan(metrics: FaceMetrics = measured, goal: PresentationGoal = PresentationGoal.DOCUMENT,
        tools: Set<StyleTool> = setOf(StyleTool.HAIR), tone: CoachingTone = CoachingTone.DIRECT) = buildFaceStylePlan(metrics, goal, tools, tone)

    @Test fun `default contrast experiment changes with observed proportions`() {
        val tall = plan()
        val broad = plan(measured.copy(faceWidthToHeight = 1.1))
        assertNotEquals(tall.priorities.first().action, broad.priorities.first().action)
        assertTrue(tall.observations.first().contains("75%"))
        assertTrue(broad.observations.first().contains("110%"))
        assertTrue(tall.priorities.first().reason.contains("taller"))
        assertTrue(broad.priorities.first().reason.contains("wider"))
    }

    @Test fun `explicit goal is honored while existing emphasis is explained`() {
        val longer = plan(goal = PresentationGoal.MORE_LENGTH)
        val wider = plan(goal = PresentationGoal.MORE_WIDTH)
        assertEquals(longer.observations, wider.observations)
        assertNotEquals(longer.priorities.first().action, wider.priorities.first().action)
        assertTrue(longer.priorities.first().reason.contains("already"))
        assertFalse(wider.priorities.first().reason.contains("already"))
    }

    @Test fun `jaw observation affects definition rationale without claiming bone findings`() {
        val taper = plan(goal = PresentationGoal.MORE_DEFINITION)
        val broad = plan(measured.copy(jawToCheekWidth = 1.02), PresentationGoal.MORE_DEFINITION)
        assertNotEquals(taper.priorities.first().reason, broad.priorities.first().reason)
        assertTrue(broad.observations[1].contains("102%"))
    }

    @Test fun `only selected styling options appear and no options is valid`() {
        val glasses = plan(tools = setOf(StyleTool.FRAMES))
        assertEquals(1, glasses.priorities.size)
        assertTrue(glasses.priorities.single().title.contains("frames"))
        assertFalse(glasses.priorities.single().action.contains("beard"))
        assertEquals(3, plan(tools = StyleTool.entries.toSet()).priorities.size)
        assertTrue(plan(tools = emptySet()).priorities.single().action.contains("No styling options selected"))
    }

    @Test fun `tone changes delivery but not observations or recommendations`() {
        val direct = plan()
        val gentle = plan(tone = CoachingTone.SUPPORTIVE)
        assertNotEquals(direct.headline, gentle.headline)
        assertEquals(direct.observations, gentle.observations)
        assertEquals(direct.priorities, gentle.priorities)
    }

    @Test fun `every goal and option combination gives a bounded usable plan`() {
        for (goal in PresentationGoal.entries) for (mask in 0..7) {
            val tools = StyleTool.entries.filterIndexed { index, _ -> mask and (1 shl index) != 0 }.toSet()
            val result = plan(goal = goal, tools = tools)
            assertTrue(result.priorities.size in 1..3)
            result.priorities.forEach { assertTrue(it.reason.isNotBlank() && it.action.isNotBlank() && it.avoid.isNotBlank()) }
        }
    }

    @Test fun `invalid measurements cannot become a confident plan`() {
        for (value in listOf(Double.NaN, Double.POSITIVE_INFINITY, 0.0, -1.0)) {
            assertThrows(IllegalArgumentException::class.java) { plan(measured.copy(faceWidthToHeight = value)) }
        }
    }
}
