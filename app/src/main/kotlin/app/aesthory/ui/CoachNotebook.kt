package app.aesthory.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.aesthory.coaching.*
import app.aesthory.face.*
import java.time.LocalDate

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CoachNotebook(model: MainViewModel, planning: Boolean, back: () -> Unit) {
    val state by model.ui.collectAsStateWithLifecycle()
    val today by model.coachDate.collectAsStateWithLifecycle()
    Page {
        TextButton(onClick = back) { Text("Back to Coach") }
        if (planning) {
            var days by rememberSaveable { mutableIntStateOf(30) }
            var minutes by rememberSaveable { mutableIntStateOf(10) }
            var chosen by rememberSaveable { mutableStateOf(state.profile?.coaches.orEmpty().map { it.name }) }
            Text("Build my plan", style = MaterialTheme.typography.displaySmall)
            Text("Start with your goals. Pick the areas you want to work on.")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CoachMode.entries.forEach { mode ->
                    FilterChip(mode.name in chosen, {
                        chosen = if (mode.name in chosen) chosen - mode.name else chosen + mode.name
                    }, { Text(mode.displayName) }, Modifier.heightIn(min = 48.dp))
                }
            }
            SectionHeading("Daily time")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(5, 10, 15).forEach { n ->
                    FilterChip(minutes == n, { minutes = n }, { Text("$n min") }, Modifier.heightIn(min = 48.dp))
                }
            }
            SectionHeading("How long?")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(30, 60, 90).forEach { n ->
                    FilterChip(days == n, { days = n }, { Text("$n days") }, Modifier.heightIn(min = 48.dp))
                }
            }
            if (chosen.isEmpty()) { Text("Choose a focus to see your plan."); return@Page }
            val focus = chosen.map(CoachMode::valueOf).toSet()
            val pack = remember(today, days, minutes, focus) { transformationPlan(today, days, minutes, focus) }
            val routines by model.routines.collectAsStateWithLifecycle()
            val id = remember(pack) { "pack:" + pack.fingerprint }
            val added = routines.any { it.id == id }
            val daily = pack.habits.dropLast(1)
            SectionHeading("Your daily routine", "$today through ${pack.habits.first().schedule.endDate} · ${daily.sumOf { it.minutes ?: 0 }} min")
            val missing = focus.map { it.displayName } - daily.map { it.category }.toSet()
            if (missing.isNotEmpty()) Text("Increase daily time or choose fewer areas to include " + missing.joinToString())
            daily.forEach {
                Text(it.title + " · " + it.minutes + " min", style = MaterialTheme.typography.titleMedium)
                Text(it.instructions)
            }
            Text("Plus a weekly check-in, starting ${today.plusDays(6)}. This adds a separate routine alongside your existing actions.")
            ActionButton(if (added) "Added to Today" else "Start my plan", !added && !state.busy && missing.isEmpty()) { model.startPlan(pack) }
        } else {
            val notes by model.references.collectAsStateWithLifecycle()
            val preferences = remember(notes) { trialPreferences(notes) }
            val entries = notes.filter { !it.archived && (it.id.startsWith("chat:") || it.id.startsWith("report:")) }
                .sortedByDescending { it.id.split(':').firstNotNullOfOrNull { part -> part.toLongOrNull() } ?: 0L }
            var limit by remember { mutableIntStateOf(10) }
            Text("Saved reviews & chats", style = MaterialTheme.typography.displaySmall)
            Text("Private notes on this phone. Archived notes stay in Products & references and are excluded from follow-ups.")
            if (entries.isEmpty()) Text("Save a style review or a coaching exchange to see it here.")
            entries.take(limit).forEach { entry ->
                key(entry.id) {
                    var open by rememberSaveable { mutableStateOf(false) }
                    DestinationRow(entry.title, (entry.sourceDay?.let { LocalDate.ofEpochDay(it).toString() } ?: "Undated") +
                        if (open) " · Close" else " · Read") { open = !open }
                    if (open) {
                        if (entry.id.startsWith("report:")) {
                            val routines by model.routines.collectAsStateWithLifecycle()
                            val added = routines.any { it.id == "experiment:" + entry.id }
                            if (!entry.id.endsWith(":BASELINE")) ActionButton(if (added) "Experiment in Routines" else "Try the first idea for 7 days",
                                !added && !state.busy) { model.startExperiment(entry) }
                            reportMove(entry.id)?.let { move ->
                                Text("How did this work for you?", style = MaterialTheme.typography.titleMedium)
                                Text("Your latest choice applies to this styling step across reviews. It stays on this phone unless you back it up.")
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TrialResult.entries.forEach { result ->
                                        FilterChip(preferences[move] == result, {
                                            model.saveReference(trialFeedback(entry, result, today)) {}
                                        }, { Text(result.label) }, Modifier.heightIn(min = 48.dp), enabled = !state.busy)
                                    }
                                }
                                if (preferences[move] != null) TextButton(enabled = !state.busy, onClick = {
                                    model.archiveReference("trial:" + move.name, true)
                                }) { Text("Reset this preference") }
                            }
                            var note by remember { mutableStateOf("") }
                            OutlinedTextField(note, { if (it.length <= 1000) note = it },
                                label = { Text("What changed? Keep, adjust or undo?") }, modifier = Modifier.fillMaxWidth())
                            val updated = entry.content + "\n\n" + today + " · Follow-up\n" + note.trim()
                            if (updated.length > 32000) Text("Report full. Save a separate library note.")
                            TextButton(enabled = !state.busy && note.isNotBlank() && updated.length <= 32000,
                                onClick = { model.saveReference(entry.copy(content = updated)) { note = "" } }) { Text("Save follow-up") }
                        }
                        Text(entry.content)
                        TextButton(onClick = { model.archiveReference(entry.id, true) }) { Text("Archive") }
                    }
                }
            }
            if (limit < entries.size) TextButton(onClick = { limit += 10 }) { Text("Show more") }
        }
    }
}
