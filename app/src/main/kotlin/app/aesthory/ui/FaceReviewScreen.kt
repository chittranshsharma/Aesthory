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
                    val plan = remember(review, tools, tone) { buildFaceStylePlan(review.metrics, review.goal, tools, tone) }
                    var saved by remember(photo, tools, tone, state.photoAnswer) { mutableStateOf(false) }
                    ActionButton(if (saved) "Report saved" else "Save style report", !saved && !state.busy) {
                        val note = app.aesthory.coaching.styleReport(review, plan, goalLabel(review.goal), state.photoAnswer, model.coachDate.value)
                        model.saveReference(note) { saved = true }
                    }
                    Text("Find it in Coach → Saved reports & conversations. Includes the written review and any Groq reply. Save the photo separately.")
                    FacePlanContent(plan, review)
                    if (state.keyConfigured) {
                        var confirm by remember(photo, goal, tools, tone) { mutableStateOf(false) }
                        OutlinedButton(enabled = !state.busy, onClick = { confirm = true }) { Text("Ask Groq about this photo") }
                        if (confirm) AlertDialog(onDismissRequest = { confirm = false },
                            title = { Text("Share this photo with Groq?") },
                            text = { Text("Groq’s preview vision model will receive a resized copy of this photo, its measurements, your goal, styling choices and tone. This uses your account quota. No other photos or records are included.") },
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
internal fun FacePlanContent(plan: FaceStylePlan, review: FaceReview.Measured) {
    val locale = LocalConfiguration.current.locales[0]
    SectionHeading("Your style review", "On-device measurements + styling rules. Not a beauty score.")
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(plan.headline, style = MaterialTheme.typography.headlineLarge)
            Text(plan.priorities.first().reason)
            Text(plan.priorities.first().action, style = MaterialTheme.typography.titleMedium)
        }
    }
    SectionHeading("What the photo shows")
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
    SectionHeading("Make the verdict yours")
    Text(plan.checkpoint)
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
