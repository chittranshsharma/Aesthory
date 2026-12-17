package app.aesthory.ui

import android.app.DatePickerDialog
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.aesthory.progress.*
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private fun Double.pretty() = java.math.BigDecimal.valueOf(this).setScale(2, java.math.RoundingMode.HALF_UP)
    .stripTrailingZeros().toPlainString()

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BodyTrendsScreen(model: MainViewModel, photos: () -> Unit, back: () -> Unit) {
    val state by model.ui.collectAsStateWithLifecycle()
    val today by model.coachDate.collectAsStateWithLifecycle()
    val rows by model.measurements.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var metric by rememberSaveable { mutableStateOf(BodyMetric.WEIGHT) }
    var span by rememberSaveable { mutableIntStateOf(90) }
    var entering by rememberSaveable { mutableStateOf(false) }
    val zone = ZoneId.systemDefault()
    Page {
        TextButton(onClick = back) { Text("Back to you") }
        Text("Body trends", style = MaterialTheme.typography.displaySmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BodyMetric.entries.forEach { item ->
                FilterChip(metric == item, { metric = item }, { Text(item.label) }, Modifier.heightIn(min = 48.dp))
            }
        }
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            listOf(30, 90, 0).forEachIndexed { index, length ->
                SegmentedButton(span == length, { span = length }, SegmentedButtonDefaults.itemShape(index, 3)) {
                    Text(if (length == 0) "All time" else "$length days")
                }
            }
        }
        key(metric, span, today, zone, rows) {
            val points by produceState<List<Reading>?>(null) {
                value = withContext(Dispatchers.Default) { bodyTrend(rows, metric, today, span.takeIf { it > 0 }, zone) }
            }
            points?.let { TrendChart(metric, it) } ?: LinearProgressIndicator()
        }
        ActionButton("Log " + metric.label.lowercase(), !state.busy) { entering = true }
        Text("Each dot is the last entry for that measurement on a local day. Lines connect recorded values only.")
        DestinationRow("Compare progress photos", "See two dates together with matching measurements.") { photos() }
    }
    if (entering) {
        var input by rememberSaveable { mutableStateOf("") }
        var epoch by rememberSaveable { mutableLongStateOf(today.toEpochDay()) }
        val day = LocalDate.ofEpochDay(epoch)
        val entry = input.trim().replace(',', '.').toDoubleOrNull()?.let { runCatching { metric.entry(it) }.getOrNull() }
        AlertDialog(onDismissRequest = { if (!state.busy) entering = false },
            title = { Text("Log " + metric.label.lowercase()) },
            text = { Column {
                OutlinedButton(onClick = {
                    DatePickerDialog(context, { _, y, m, d -> epoch = LocalDate.of(y, m + 1, d).toEpochDay() },
                        day.year, day.monthValue - 1, day.dayOfMonth).apply {
                        datePicker.maxDate = System.currentTimeMillis()
                    }.show()
                }) { Text("Date · $day") }
                NumberField(input, { if (it.length <= 10 && it.all { c -> c.isDigit() || c == '.' || c == ',' }) input = it },
                    metric.label + " (" + metric.unit + ")")
                if (input.isNotEmpty() && entry == null) Text(if (metric == BodyMetric.FAT) "Enter more than 0 and less than 100." else "Enter a positive number.")
            } },
            confirmButton = { TextButton(enabled = entry != null && !state.busy && day <= today, onClick = {
                model.logReading(day, requireNotNull(entry)) {
                    if (span > 0 && day <= today.minusDays(span.toLong())) span = 0
                    entering = false
                }
            }) { Text("Save") } },
            dismissButton = { TextButton(enabled = !state.busy, onClick = { entering = false }) { Text("Cancel") } })
    }
}

@Composable
private fun TrendChart(metric: BodyMetric, points: List<Reading>) {
    val unit = metric.unit
    val color = MaterialTheme.colorScheme.primary
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val last = points.lastOrNull()
            if (last == null) {
                Text("No ${metric.label.lowercase()} entries in this period. Log a value or choose a wider range.")
            } else {
                Text("${last.value.pretty()} $unit", style = MaterialTheme.typography.headlineLarge)
                Text("Latest · ${last.date}")
                val first = points.first()
                if (first == last) Text("Log another date to see your trend.")
                else {
                    val delta = last.value - first.value
                    val change = (if (delta > 0) "+" else "") + delta.pretty() + if (metric == BodyMetric.FAT) " percentage points" else " $unit"
                    Text("$change since ${first.date}", style = MaterialTheme.typography.titleMedium)
                    val low = points.minOf { it.value }
                    val high = points.maxOf { it.value }
                    val duration = last.date.toEpochDay() - first.date.toEpochDay()
                    Text("Range · ${low.pretty()} – ${high.pretty()} $unit")
                    Canvas(Modifier.fillMaxWidth().height(144.dp).padding(6.dp).semantics {
                        contentDescription = "${points.size} readings over $duration days, from ${first.value.pretty()} to ${last.value.pretty()} $unit"
                    }) {
                        var previous: Offset? = null
                        points.forEach { point ->
                            val x = size.width * ((point.date.toEpochDay() - first.date.toEpochDay()).toDouble() / duration).toFloat()
                            val y = size.height * (if (low == high) 0.5f else ((high - point.value) / (high - low)).toFloat())
                            val dot = Offset(x, y)
                            previous?.let { drawLine(color, it, dot, 3.dp.toPx()) }
                            drawCircle(color, 4.dp.toPx(), dot)
                            previous = dot
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(first.date.toString(), Modifier.weight(1f))
                        Text(last.date.toString())
                    }
                    var count by remember { mutableIntStateOf(0) }
                    TextButton(onClick = { count = if (count >= points.size) 0 else count + 10 }) {
                        Text(if (count >= points.size) "Hide readings" else if (count == 0) "See readings" else "Show more")
                    }
                    points.asReversed().take(count).forEach { Text("${it.date} · ${it.value.pretty()} $unit") }
                }
            }
        }
    }
}

@Composable
internal fun PeriodMeasurements(model: MainViewModel, window: ProgressWindow) {
    val rows by model.measurements.collectAsStateWithLifecycle()
    val zone = ZoneId.systemDefault()
    key(rows, window.start, window.end, zone) {
        val summaries by produceState<List<String>>(emptyList()) {
            value = withContext(Dispatchers.Default) {
                val days = (window.end.toEpochDay() - window.start.toEpochDay()).toInt() + 1
                BodyMetric.entries.mapNotNull { metric ->
                    val points = bodyTrend(rows, metric, window.end, days, zone)
                    if (points.size < 2) return@mapNotNull null
                    metric.label + " · " + points.first().value.pretty() + " → " +
                        points.last().value.pretty() + " " + metric.unit + " · " + points.size + " dates"
                }
            }
        }
        if (summaries.isNotEmpty()) {
            SectionHeading("Body changes", "First and last readings in this period across all routines. These stay out of Groq drafts.")
            summaries.forEach { Text(it) }
        }
    }
}
