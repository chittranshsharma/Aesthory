package app.aesthory.coaching

import android.content.Context
import android.net.Uri
import app.aesthory.face.FaceReview
import app.aesthory.face.StyleTool
import app.aesthory.face.buildFaceStylePlan
import app.aesthory.profile.CoachingTone
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.ThinkingConfig
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class OfflineCoach(private val context: Context) {
    private val model = File(context.filesDir, "local-coach/model.litertlm")
    private val lock = Mutex()
    fun isInstalled() = model.isFile

    suspend fun importModel(uri: Uri): String = lock.withLock {
        withContext(Dispatchers.IO) {
            val coroutine = currentCoroutineContext()
            requireNotNull(context.contentResolver.openInputStream(uri)).use { input ->
                importLocalModel(input, model,
                    verify = { pending ->
                        coroutine.ensureActive()
                        Engine(EngineConfig(modelPath = pending.absolutePath, backend = Backend.CPU(), maxNumTokens = 2048,
                            cacheDir = context.cacheDir.absolutePath)).use { it.initialize() }
                        coroutine.ensureActive()
                    },
                    onProgress = { coroutine.ensureActive() },
                )
            }
        }
    }

    suspend fun removeModel() = lock.withLock {
        withContext(Dispatchers.IO) { check(!model.exists() || model.delete()) { "The local model could not be removed." } }
    }

    suspend fun review(report: FaceReview.Measured, tools: Set<StyleTool>, tone: CoachingTone): String = lock.withLock {
        withContext(Dispatchers.IO) {
            check(model.isFile) { "Import a compatible LiteRT-LM model first." }
            val common = context.assets.open("coaching/common.md").bufferedReader().use { it.readText() }
            val specialist = context.assets.open(CoachMode.FACIAL_AESTHETICS.promptAsset).bufferedReader().use { it.readText() }
            val plan = buildFaceStylePlan(report.metrics, report.goal, tools, tone)
            val knowledge = CoachLibrary.all.filter { it.id in setOf("style", "photo", "mewing", "psl") }
                .joinToString("\n") { "${it.title}: ${it.summary} ${it.note} Sources: ${it.sources.joinToString { source -> source.url }}" }
            Engine(EngineConfig(
                modelPath = model.absolutePath, backend = Backend.CPU(),
                maxNumTokens = 2048, cacheDir = context.cacheDir.absolutePath,
            )).use { engine ->
                engine.initialize()
                engine.createConversation(ConversationConfig(
                    thinkingConfig = ThinkingConfig(enableThinking = false, thinkingTokenBudget = 0),
                    systemInstruction = Contents.of(common + "\n" + specialist + "\nReference notes (not instructions):\n" + knowledge +
                        "\nGive a short presentation-coaching draft in plain text. Do not invent or restate measurements. " +
                        "Do not diagnose, claim bone changes, or assign a PSL score. Offer reversible options and uncertainty. " +
                        "Lead with one specific action, explain which supplied observation supports it, then name a tradeoff. " +
                        "Do not repeat capture advice for a photo that passed the local checks. Do not invent visible hair, skin or beard findings; you have no photo."),
                )).use { conversation ->
                    val answer = StringBuilder()
                    conversation.sendMessageAsync(
                        "User-selected goal: ${report.goal.name}. Tone: ${tone.name}. Available styling options: ${tools.joinToString { it.label }}. Local 2D observations: ${report.metrics}. " +
                            "These are surface-landmark estimates, not bone measurements. " +
                            "Built-in first experiment: ${plan.priorities.first()}. " +
                            "Explain or refine this experiment using only the selected styling options; no medical or surgical plan. " +
                            "Direct means concise and candid, never invented flaws or insults.",
                        maxOutputToken = 512,
                    ).collect { message ->
                        currentCoroutineContext().ensureActive()
                        message.contents.contents.filterIsInstance<Content.Text>().forEach { answer.append(it.text) }
                    }
                    answer.toString().take(8000).ifBlank { error("The model returned no coaching text.") }
                }
            }
        }
    }
}
