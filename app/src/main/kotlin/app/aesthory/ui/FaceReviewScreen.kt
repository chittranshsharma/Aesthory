package app.aesthory.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.aesthory.face.*
import app.aesthory.coaching.matchesReview
import app.aesthory.profile.CoachingTone

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AnalyzeScreen(model: MainViewModel, onBack: () -> Unit) {
    val state by model.ui.collectAsStateWithLifecycle()
    var goalName by rememberSaveable { mutableStateOf((state.photo?.review as? FaceReview.Measured)?.goal?.name ?: PresentationGoal.DOCUMENT.name) }
    var customizing by rememberSaveable { mutableStateOf(false) }
    val goal = PresentationGoal.valueOf(goalName)
    val tools = state.photoTools
    val tone = state.photoTone ?: state.profile?.tone ?: CoachingTone.DIRECT
    val direct = tone == CoachingTone.DIRECT
    LaunchedEffect(state.photo?.bitmap) { if (state.photo != null) customizing = false }
    val secondPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) model.comparePortrait(uri)
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) model.analyze(uri, goal) }
    Page {
        TextButton(onClick = onBack) { Text("Back to your coach") }
        Text("Your look. Your next move.", style = MaterialTheme.typography.displaySmall)
        Text("Find a styling direction from your photo and your preferences. The first review runs on your phone.")
        ActionButton(if (state.photo == null) "Choose a face photo" else "Choose another photo", enabled = !state.busy) {
            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
        if (state.photo != null) {
            TextButton(onClick = { customizing = !customizing }) { Text(if (customizing) "Close preferences" else "Adjust goal, styling & tone") }
        }
        if (state.photo == null || customizing) {
        SectionHeading("What effect do you want?")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            PresentationGoal.entries.forEach { option -> FilterChip(selected = goal == option, enabled = !state.busy,
                onClick = { goalName = option.name; model.changePhotoGoal(option) },
                label = { Text(goalLabel(option)) }, modifier = Modifier.heightIn(min = 48.dp)) }
        }
        SectionHeading("What can you work with?", "Choose only what you use. No shopping required.")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            StyleTool.entries.forEach { option -> FilterChip(selected = option in tools, enabled = !state.busy,
                onClick = { model.setPhotoOptions(if (option in tools) tools - option else tools + option, tone) },
                label = { Text(option.label) }, modifier = Modifier.heightIn(min = 48.dp)) }
        }
        if (StyleTool.HAIR in tools) {
            Text("How do you wear your hair?", style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HairSetup.entries.forEach { setup ->
                    FilterChip(state.hairSetup == setup, { model.setHairSetup(setup) }, { Text(setup.label) },
                        modifier = Modifier.heightIn(min = 48.dp), enabled = !state.busy)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = direct, enabled = !state.busy, onClick = { model.setPhotoOptions(tools, CoachingTone.DIRECT) }, label = { Text("Straight talk") }, modifier = Modifier.heightIn(min = 48.dp))
            FilterChip(selected = !direct, enabled = !state.busy, onClick = { model.setPhotoOptions(tools, CoachingTone.SUPPORTIVE) }, label = { Text("Gentler") }, modifier = Modifier.heightIn(min = 48.dp))
        }
        }
        if (state.photo == null) Text("One face, front-on, in an original unfiltered photo. Keep your full forehead and chin in frame.", style = MaterialTheme.typography.bodySmall)
        state.photo?.let { photo ->
            Image(photo.bitmap.asImageBitmap(), contentDescription = "Your selected photo", modifier = Modifier.fillMaxWidth().heightIn(max = 144.dp))
            when (val review = photo.review) {
                is FaceReview.Recapture -> {
                    SectionHeading("This view can't support a measurement")
                    review.issues.forEach { Text(captureMessage(it)) }
                    Text("A stronger verdict here would be a guess. You can still save this photo, or use the care and styling guides.")
                    TextButton(onClick = onBack) { Text("Open coaching guides") }
                }
                is FaceReview.Measured -> {
                    val notes by model.references.collectAsStateWithLifecycle()
                    val preferences = remember(notes) { trialPreferences(notes) }
                    val second = state.comparisonMetrics
                    val plan = remember(review, tools, tone, state.hairSetup, second, preferences) {
                        personalReview(review, second, tools, tone, state.hairSetup, preferences)
                    }
                    if (second == null) {
                        OutlinedButton(enabled = !state.busy, onClick = {
                            secondPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }) { Text("Check a second photo") }
                        Text("Use another front view of yourself. Only the measurements are compared on this phone.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        Text(plan.observations.first(), style = MaterialTheme.typography.titleMedium)
                        TextButton(enabled = !state.busy, onClick = model::removeComparison) { Text("Use first photo only") }
                    }
                    FacePlanContent(plan, review) {
                        val today by model.coachDate.collectAsStateWithLifecycle()
                        val note = remember(photo, plan, state.photoAnswer, today) {
                            app.aesthory.coaching.styleReport(review, plan, goalLabel(review.goal), state.photoAnswer, today)
                        }
                        val saved = remember(notes, note) { notes.find { it.matchesReview(note) } }
                        if (saved == null) {
                            ActionButton("Save style report", !state.busy) { model.saveCoachNote(note) }
                        } else if (plan.priorities.first().move != null) {
                            val routines by model.routines.collectAsStateWithLifecycle()
                            val added = routines.any { it.id == "experiment:" + saved.id }
                            ActionButton(if (added) "Added to Today" else "Try this for 7 days", !added && !state.busy) {
                                model.startExperiment(saved)
                            }
                        }
                        Text(if (saved == null) "The written review stays in Coach. Save the photo separately." else "Report saved in Coach. The photo is separate.")
                    }

                    if (state.keyConfigured) {
                        Text("Groq reviews the first photo independently. Your second photo and feedback stay private.")
                        var confirm by remember(photo, goal, tools, tone, state.hairSetup) { mutableStateOf(false) }
                        OutlinedButton(enabled = !state.busy, onClick = { confirm = true }) { Text("Ask Groq about this photo") }
                        if (confirm) AlertDialog(onDismissRequest = { confirm = false },
                            title = { Text("Share this photo with Groq?") },
                            text = { Text("Groq’s preview vision model will receive a resized copy of this photo, its measurements, your goal, styling choices, first-photo suggestion and tone. This uses your account quota. No other photos or records are included.") },
                            confirmButton = { TextButton(onClick = { confirm = false; model.askAboutPhoto() }) { Text("Send once") } },
                            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Keep private") } })
                    } else Text("For a second opinion, connect Groq in You → Groq AI.")
                }
            }
            ActionButton("Keep as a progress photo", enabled = !state.busy, onClick = model::beginAnalyzedPhoto)
        }
        state.photoAnswer?.let { Text("Groq’s second opinion", style = MaterialTheme.typography.headlineMedium); Text(it) }
    }
}

internal fun goalLabel(goal: PresentationGoal) = when (goal) {
    PresentationGoal.DOCUMENT -> "Find a starting point"
    PresentationGoal.MORE_LENGTH -> "More length"
    PresentationGoal.MORE_WIDTH -> "More width"
    PresentationGoal.SOFTER_PRESENTATION -> "Softer styling"
    PresentationGoal.MORE_DEFINITION -> "More definition"
}

@Composable
internal fun FacePlanContent(plan: FaceStylePlan, review: FaceReview.Measured, actions: @Composable () -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    SectionHeading("Your verdict", "A styling experiment based on this photo and your choices.")
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(plan.headline, style = MaterialTheme.typography.headlineLarge)
            Text(plan.priorities.first().reason)
            Text(plan.priorities.first().action, style = MaterialTheme.typography.titleMedium)
        }
    }
    Text(plan.checkpoint, style = MaterialTheme.typography.titleMedium)
    actions()
    SectionHeading("What the photo shows")
    if (plan.observations.first().startsWith("Both photos")) Text("First → second. Ratios within 5 percentage points and slopes within 4° count as similar. These are rough checks. Descriptions below refer to the first photo.")
    plan.observations.forEach { Text(it) }
    plan.priorities.forEachIndexed { index, priority ->
        var expanded by rememberSaveable(priority.title) { mutableStateOf(index == 0) }
        Column(Modifier.animateContentSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { expanded = !expanded }, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
                Text("${index + 1}. ${priority.title}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text(if (expanded) "Close" else "Read", modifier = Modifier.padding(start = 12.dp))
            }
            if (expanded) {
                if (index > 0) { Text(priority.reason); Text(priority.action) }
                Text("Skip this", style = MaterialTheme.typography.titleSmall)
                Text(priority.avoid)
            }
        }
    }
    var details by rememberSaveable { mutableStateOf(false) }
    TextButton(onClick = { details = !details }) { Text(if (details) "Hide measurements & limits" else "Measurements & limits") }
    if (details) {
        val m = review.metrics
        listOf("Face width / height" to m.faceWidthToHeight, "Jaw contour / cheek width" to m.jawToCheekWidth,
            "Inner / outer eye span" to m.innerToOuterEyeSpan, "Lower-face share" to m.lowerFaceShare,
            "Image-left eye-corner slope (degrees)" to m.imageLeftEyeTiltDegrees, "Image-right eye-corner slope (degrees)" to m.imageRightEyeTiltDegrees
        ).forEach { (label, number) -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(label, modifier = Modifier.weight(1f)); Text(String.format(locale, "%.2f", number))
        } }
        Text("Camera distance, pose and landmark error affect these 2D estimates. Styling suggestions are preference-based experiments, not clinical findings. This check does not assess skin conditions, hair density, hidden bones, surgical suitability or an objective PSL rating.", style = MaterialTheme.typography.bodySmall)
    }
}

private fun captureMessage(issue: CaptureIssue) = when (issue) {
    CaptureIssue.ONE_FACE_REQUIRED -> "The detector needs exactly one face. Use a solo portrait with the face clearly visible."
    CaptureIssue.INCOMPLETE_LANDMARKS -> "Some required facial points are missing. Try a view with the eyes, cheeks and chin unobstructed."
    CaptureIssue.IMAGE_TOO_SMALL -> "The image is under 512 pixels on one side. Choose the original image rather than a thumbnail."
    CaptureIssue.CROPPED_FACE -> "Some measured facial points fall outside the image. Include both cheeks, the forehead and chin."
    CaptureIssue.FACE_TOO_SMALL -> "The visible face is too small for these ratios. Choose a closer original portrait that still includes the whole face."
    CaptureIssue.LEVEL_CAMERA -> "The eye line is tilted beyond the supported angle. Use a level front view so the angle doesn't drive the result."
    CaptureIssue.FACE_FORWARD -> "The detected nose is too far off-center for this check. A turned face changes apparent cheek and jaw widths; use a front view."
    CaptureIssue.RELAX_EXPRESSION -> "A strong mouth expression can move the measured outline. Try a relaxed expression for comparable proportions."
}
