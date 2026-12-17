package app.aesthory.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.aesthory.progress.*

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ProgressComparison(model: MainViewModel, back: () -> Unit, draft: (String) -> Unit) {
    val routines by model.progressRoutines.collectAsStateWithLifecycle(emptyList())
    val today by model.coachDate.collectAsStateWithLifecycle()
    val state by model.ui.collectAsStateWithLifecycle()
    var selected by rememberSaveable { mutableStateOf("") }
    var days by rememberSaveable { mutableIntStateOf(7) }
    Page {
        TextButton(onClick = back) { Text("Back to Coach") }
        Text("Your progress", style = MaterialTheme.typography.displaySmall)
        val routine = routines.find { it.id == selected } ?: routines.lastOrNull()
        if (routine == null) {
            Text("Start a plan or add a routine to see your progress here.")
            return@Page
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            routines.forEach { item ->
                FilterChip(item.id == routine.id, { selected = item.id }, { Text(item.name + if (item.archived) " (archived)" else "") },
                    modifier = Modifier.heightIn(min = 48.dp))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(7, 28).forEach { length ->
                FilterChip(days == length, { days = length }, { Text("Last $length days") },
                    modifier = Modifier.heightIn(min = 48.dp))
            }
        }
        key(routine.id, days, today) {
            val windows by remember { model.progress(today, days, routine.id) }.collectAsStateWithLifecycle(emptyList())
            if (windows.isEmpty()) {
                LinearProgressIndicator()
            } else {
                Text(windows.takeaway(), style = MaterialTheme.typography.titleMedium)
                windows.forEachIndexed { index, window ->
                    val color = if (index == 0) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
                    Card(colors = CardDefaults.cardColors(containerColor = color), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(if (index == 0) "Through today" else "Previous $days days", style = MaterialTheme.typography.titleMedium)
                            Text("${window.start} to ${window.end}")
                            if (window.partialHistory) Text("Schedule history starts ${window.knownFrom}")
                            val rate = window.rate
                            if (rate != null) {
                                Text("$rate%  ·  ${window.matched} of ${window.due} due", style = MaterialTheme.typography.headlineSmall)
                                LinearProgressIndicator(progress = { rate / 100f }, modifier = Modifier.fillMaxWidth())
                                Text(window.insight)
                            } else Text(if (window.knownFrom > window.end) "Schedule unknown" else "Nothing scheduled")
                            val log = window.records
                            Text("${log.completed} done · ${log.partial} partial · ${log.skipped} skipped")
                            val time = log.recordedSeconds?.toLong()
                            Text("${log.days} active days · " + (time?.let { "${it / 60}m ${it % 60}s recorded" } ?: "No time logged"))
                        }
                    }
                }
                Text("Rates count only actions due under each day's final schedule. Rest days and pauses don't break streaks. Today is still in progress. Older check-ins stay visible even without schedule history.", style = MaterialTheme.typography.bodySmall)
                PeriodMeasurements(model, windows.first())
                if (routine.id.startsWith("experiment:")) {
                    val notes by model.references.collectAsStateWithLifecycle()
                    val report = notes.find { !it.archived && it.id == routine.id.removePrefix("experiment:") }
                    val followUps = report?.content?.split("\n\n")?.filter { it.contains(" · Follow-up\n") }.orEmpty()
                    SectionHeading("Your observations", "From the linked style review")
                    if (followUps.isEmpty()) Text("Add a follow-up in Saved reports & conversations.")
                    followUps.forEach { Text(it) }
                }
                if (state.keyConfigured) {
                    Text("Review and edit the totals, focus and coaching tone before sending. Private notes stay here.")
                    ActionButton("Draft a question for Groq") {
                        val profile = state.profile
                        draft(progressQuestion(windows, profile?.coaches.orEmpty(), profile?.tone))
                    }
                } else Text("For a personal review, connect Groq in You. Your comparison works without it.")
            }
        }
    }
}
