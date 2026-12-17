package app.aesthory.data

import androidx.room.withTransaction
import app.aesthory.coaching.StarterRoutine
import app.aesthory.profile.BodyMeasurements
import app.aesthory.profile.ProfileBaseline
import app.aesthory.routines.CompletionInput
import app.aesthory.routines.CompletionStatus
import app.aesthory.routines.HabitSchedule
import app.aesthory.routines.HabitState
import app.aesthory.routines.TrackingSettings
import app.aesthory.routines.RoutinePack
import app.aesthory.routines.PackHabit
import java.time.Clock
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import app.aesthory.library.*
import app.aesthory.workouts.*

data class HabitDraft(
    val title: String,
    val categoryId: String,
    val schedule: HabitSchedule,
    val instructions: String = "",
    val estimatedMinutes: Int? = null,
    val tracking: TrackingSettings = TrackingSettings(),
    val purpose: String = "",
    val tags: List<String> = emptyList(),
    val shortInstructions: String = "",
    val products: List<ProductChoice> = emptyList(),
    val referenceIds: List<String> = emptyList(),
) {
    init {
        require(title.isNotBlank() && title.length <= 120 && categoryId.isNotBlank())
        require(instructions.length <= 8000 && purpose.length <= 1000 && shortInstructions.length <= 2000)
        require(estimatedMinutes == null || estimatedMinutes in 1..1440)
        require(tags.size <= 10 && tags.all { it.isNotBlank() && it.length <= 40 } && tags.distinct().size == tags.size)
        require(products.size <= 20 && products.map { it.id }.distinct().size == products.size && products.all { it.usageNote.length <= 2000 })
        require(referenceIds.size <= 20 && referenceIds.distinct().size == referenceIds.size)
        require(tracking.items.size <= 50 && tracking.items.all { it.length <= 240 } && (tracking.unit?.length ?: 0) <= 40)
    }
}

data class TodayHabit(val habit: CurrentHabit, val event: CompletionEventEntity?)
data class HistoryEntry(val event: CompletionEventEntity, val definition: HabitVersionEntity, val links: HabitLinks)

class AesthoryRepository(private val db: AesthoryDatabase, private val clock: Clock? = null) {
    private val time = clock ?: Clock.systemUTC()
    private fun localDay() = LocalDate.now(clock ?: Clock.systemDefaultZone()).toEpochDay()
    private val dao = db.records()
    val progressRoutines = dao.progressRoutines()
    fun scheduleHistory(routine: String) = dao.history(routine)

    private suspend fun snapshot(id: String, day: Long = localDay()) {
        val habit = requireNotNull(dao.getHabit(id))
        val active = habit.state == HabitState.ACTIVE && dao.getRoutine(habit.routineId)?.archived == false
        dao.saveChange(ScheduleChange(id, day, habit.currentVersion, active, dao.changeOn(id, day)?.baseline == true))
    }

    private suspend fun restoreRoutine(id: String) {
        if (dao.getRoutine(id)?.archived == true) {
            dao.restoreRoutine(id)
            val day = localDay()
            dao.getHabits(id).forEach { snapshot(it.id, day) }
        }
    }
    val workouts = dao.observeWorkouts()
    suspend fun previewWorkouts(incoming: List<WorkoutBundle>): WorkoutPreview = db.withTransaction {
        require(incoming.size in 1..1000 && incoming.map { it.workout.id }.distinct().size == incoming.size)
        incoming.forEach(::validateWorkout)
        WorkoutPreview(incoming.map { WorkoutCandidate(it, dao.workout(it.workout.id)) })
    }
    // Return a fresh preview if any record changed since review; no partial writes.
    suspend fun saveWorkouts(preview: WorkoutPreview, replaceChanged: Boolean): WorkoutPreview? = db.withTransaction {
        val fresh = previewWorkouts(preview.items.map { it.incoming })
        if (fresh.items.zip(preview.items).any { (now, before) -> now.existing?.workout?.revision != before.existing?.workout?.revision } || (fresh.changed > 0 && !replaceChanged)) return@withTransaction fresh
        fresh.items.filterNot { it.unchanged }.forEach { item ->
            dao.saveWorkout(item.incoming.workout.copy(revision = UUID.randomUUID().toString()))
            dao.clearWorkoutSets(item.incoming.workout.id)
            dao.insertWorkoutSets(item.incoming.sets)
        }
        null
    }
    val nutrition = dao.observeNutrition()
    suspend fun nutritionOn(day: Long) = dao.nutritionOn(day)
    suspend fun nutritionImport(hash: String) = dao.nutritionImport(hash)
    suspend fun saveNutrition(candidate: app.aesthory.nutrition.NutritionDay, expectedRevision: String?): app.aesthory.nutrition.NutritionSave = db.withTransaction {
        candidate.sourceHash?.let { hash -> dao.nutritionImport(hash)?.let { return@withTransaction app.aesthory.nutrition.NutritionSave.Duplicate(it.day) } }
        val existing = dao.nutritionOn(candidate.day)
        if (existing != null && existing.revision != expectedRevision) return@withTransaction app.aesthory.nutrition.NutritionSave.Replace(existing)
        // One snapshot replaces the whole day; missing nutrients stay unknown, never added to old totals.
        dao.saveNutrition(candidate)
        candidate.sourceHash?.let { dao.insertNutritionImport(app.aesthory.nutrition.NutritionImport(it, candidate.day)) }
        app.aesthory.nutrition.NutritionSave.Saved
    }
    fun weeklyTarget(day: Long) = dao.observeWeeklyTarget(day)
    fun progressLogs(end: Long) = dao.observeWeeklyLogs(end - 55, end)
    fun weeklyLogs(day: Long) = dao.observeWeeklyLogs(day, day + 6)
    suspend fun saveWeeklyTarget(target: app.aesthory.progress.WeeklyTarget) = dao.saveWeeklyTarget(target)
    val profile = dao.observeProfile()
    val measurements = dao.observeMeasurements()
    val routines = dao.observeRoutines()
    val categories = dao.observeCategories()
    val reminderActions = dao.observeReminderActions()
    val products = dao.observeProducts()
    val references = dao.observeReferences()
    val observations = dao.observeObservations()
    fun observationsFor(id: String) = dao.observationsFor(id)

    suspend fun saveProduct(product: ProductEntity) = dao.saveProduct(product)
    suspend fun saveReference(reference: ReferenceEntity) = dao.saveReference(reference)
    suspend fun archiveProduct(id: String, archived: Boolean) = db.withTransaction {
        dao.saveProduct(requireNotNull(dao.getProduct(id)).copy(archived = archived))
    }
    suspend fun archiveReference(id: String, archived: Boolean) = db.withTransaction {
        dao.saveReference(requireNotNull(dao.getReference(id)).copy(archived = archived))
    }
    suspend fun addObservation(productId: String, day: LocalDate, note: String) = db.withTransaction {
        val product = requireNotNull(dao.getProduct(productId))
        dao.insertObservation(ProductObservation(UUID.randomUUID().toString(), productId, product.name, day.toEpochDay(), time.millis(), note.trim()))
    }
    fun links(id: String, version: Int) = combine(dao.productLinks(id, version), dao.referenceLinks(id, version), ::HabitLinks)

    suspend fun saveProfile(baseline: ProfileBaseline) = db.withTransaction {
        dao.saveProfile(ProfileEntity(
            displayName = baseline.displayName?.trim()?.takeIf { it.isNotEmpty() },
            ageBand = baseline.ageBand, tone = baseline.tone, coaches = baseline.selectedCoaches,
        ))
        if (baseline.measurements != BodyMeasurements()) recordMeasurements(baseline.measurements)
    }

    suspend fun recordMeasurements(values: BodyMeasurements, atMillis: Long = time.millis()): Long {
        require(values != BodyMeasurements()) { "Enter at least one measurement." }
        requireNotNull(dao.getProfile()) { "Create the local profile first." }
        return dao.insertMeasurement(MeasurementEntity(recordedAtMillis = atMillis, values = values))
    }

    suspend fun createCategory(name: String): String {
        require(name.isNotBlank())
        val id = UUID.randomUUID().toString()
        dao.insertCategory(CategoryEntity(id, name.trim()))
        return id
    }

    suspend fun startExperiment(report: ReferenceEntity, start: LocalDate) = db.withTransaction {
        require(report.id.startsWith("report:") && !report.archived && dao.getReference(report.id) == report)
        require(!report.id.endsWith(":BASELINE"))
        val move = app.aesthory.face.reportMove(report.id)
        val id = "experiment:" + report.id
        if (dao.getRoutine(id) != null) {
            restoreRoutine(id)
            return@withTransaction
        }
        val category = createCategory("Style experiment")
        dao.insertRoutine(RoutineEntity(id, "7-day style experiment · " + start, time.millis()))
        val end = start.plusDays(6)
        addHabit(id, HabitDraft(move?.title ?: "Try my chosen style change", category, HabitSchedule(start, endDate = end),
            move?.step ?: "Open the linked review and try just the first styling idea. Keep the rest of your routine steady.",
            referenceIds = listOf(report.id)))
        addHabit(id, HabitDraft("Keep, adjust or undo?", category, HabitSchedule(end, endDate = end),
            (move?.check?.plus(" ") ?: "") + "Open Coach → Saved reports & conversations. Add a follow-up to the original review with your decision.",
            referenceIds = listOf(report.id)))
    }

    suspend fun createRoutine(name: String): String {
        require(name.isNotBlank())
        val id = UUID.randomUUID().toString()
        dao.insertRoutine(RoutineEntity(id, name.trim(), time.millis()))
        return id
    }

    suspend fun addStarter(starter: StarterRoutine, start: LocalDate): String = db.withTransaction {
        val id = "starter:${starter.id}"
        if (dao.getRoutine(id) != null) {
            restoreRoutine(id)
            return@withTransaction id
        }
        val category = createCategory(starter.focus.displayName)
        dao.insertRoutine(RoutineEntity(id, starter.name, time.millis()))
        starter.steps.forEach { step -> addHabit(id, HabitDraft(step.title, category, HabitSchedule(start), step.instructions, step.minutes)) }
        id
    }

    suspend fun exportRoutine(id: String): RoutinePack = db.withTransaction {
        val routine = requireNotNull(dao.getRoutine(id))
        val categories = dao.getCategories().associateBy { it.id }
        RoutinePack(routine.name, dao.getHabits(id).filter { it.state != HabitState.ARCHIVED }.map { habit ->
            val definition = requireNotNull(dao.getVersion(habit.id, habit.currentVersion))
            PackHabit(definition.title, requireNotNull(categories[definition.categoryId]).name, definition.instructions,
                definition.estimatedMinutes, definition.schedule.toDomain(), definition.tracking, definition.purpose, definition.tags, definition.shortInstructions)
        })
    }

    suspend fun importRoutine(pack: RoutinePack): String = db.withTransaction {
        val id = "pack:${pack.fingerprint}"
        if (dao.getRoutine(id) != null) {
            restoreRoutine(id)
            return@withTransaction id
        }
        val categories = dao.getCategories().associate { it.name.lowercase(java.util.Locale.ROOT) to it.id }.toMutableMap()
        dao.insertRoutine(RoutineEntity(id, pack.name, time.millis()))
        pack.habits.forEach { habit ->
            val category = categories[habit.category.lowercase(java.util.Locale.ROOT)]
                ?: createCategory(habit.category).also { categories[habit.category.lowercase(java.util.Locale.ROOT)] = it }
            addHabit(id, HabitDraft(habit.title, category, habit.schedule, habit.instructions, habit.minutes, habit.tracking, habit.purpose, habit.tags, habit.shortInstructions))
        }
        id
    }

    suspend fun addHabit(routineId: String, draft: HabitDraft): String = db.withTransaction {
        require(dao.getRoutine(routineId)?.archived == false) { "Choose an active routine." }
        val id = UUID.randomUUID().toString()
        dao.insertHabit(HabitEntity(id, routineId, dao.getHabits(routineId).size, currentVersion = 1))
        dao.insertVersion(draft.toVersion(id, 1))
        saveLinks(id, 1, draft)
        snapshot(id)
        id
    }

    suspend fun editHabit(id: String, draft: HabitDraft) = db.withTransaction {
        val habit = requireNotNull(dao.getHabit(id)) { "Habit not found." }
        val next = habit.currentVersion + 1
        dao.insertVersion(draft.toVersion(id, next))
        saveLinks(id, next, draft)
        dao.setVersion(id, next)
        snapshot(id)
    }

    fun habits(routineId: String) = dao.observeCurrentHabits(routineId)

    suspend fun moveHabit(id: String, direction: Int) = db.withTransaction {
        require(direction == -1 || direction == 1)
        val habit = requireNotNull(dao.getHabit(id))
        val ordered = dao.getHabits(habit.routineId).map { it.id }.toMutableList()
        val from = ordered.indexOf(id)
        val to = from + direction
        if (to in ordered.indices) {
            java.util.Collections.swap(ordered, from, to)
            reorderHabits(habit.routineId, ordered)
        }
    }

    suspend fun reorderHabits(routineId: String, orderedIds: List<String>) = db.withTransaction {
        val existing = dao.getHabits(routineId).map { it.id }.toSet()
        require(orderedIds.size == existing.size && orderedIds.toSet() == existing) {
            "Reordering must include every habit exactly once."
        }
        orderedIds.forEachIndexed { position, id -> dao.setPosition(id, position) }
    }

    suspend fun setHabitState(id: String, state: HabitState) = db.withTransaction {
        requireNotNull(dao.getHabit(id))
        dao.setState(id, state)
        snapshot(id)
    }

    suspend fun archiveRoutine(id: String) = db.withTransaction {
        requireNotNull(dao.getRoutine(id))
        dao.archiveRoutine(id)
        val day = localDay()
        dao.getHabits(id).forEach { snapshot(it.id, day) }
    }

    suspend fun recordCompletion(id: String, date: LocalDate, input: CompletionInput): Long = db.withTransaction {
        val habit = requireNotNull(dao.getHabit(id))
        val definition = requireNotNull(dao.getVersion(id, habit.currentVersion))
        input.validateFor(definition.tracking)
        dao.insertEvent(CompletionEventEntity(
            habitId = id, definitionVersion = definition.version, dateDay = date.toEpochDay(),
            recordedAtMillis = time.millis(), status = input.status, value = input.value,
            checkedItems = input.checkedItems.sorted(),
        ))
    }

    suspend fun undoCompletion(id: String, date: LocalDate) =
        recordCompletion(id, date, CompletionInput(CompletionStatus.UNDONE))

    suspend fun history(id: String) = dao.getHistory(id)
    suspend fun historyDetails(id: String): List<HistoryEntry> = db.withTransaction {
        dao.getRecentHistory(id).map { event ->
            HistoryEntry(event, requireNotNull(dao.getVersion(id, event.definitionVersion)), links(id, event.definitionVersion).first())
        }
    }
    suspend fun definition(id: String, version: Int) = dao.getVersion(id, version)

    fun today(date: LocalDate) = combine(dao.observeActiveHabits(), dao.observeEventsOn(date.toEpochDay())) { habits, events ->
        val latest = events.distinctBy { it.habitId }.associateBy { it.habitId }
        habits.filter { it.definition.schedule.toDomain().isDueOn(date) }
            .map { TodayHabit(it, latest[it.definition.habitId]) }
    }

    private fun HabitDraft.toVersion(id: String, version: Int) = HabitVersionEntity(
        id, version, title.trim(), categoryId, instructions, estimatedMinutes,
        StoredSchedule.from(schedule), tracking, purpose.trim(), tags, shortInstructions.trim(),
    )

    private suspend fun saveLinks(id: String, version: Int, draft: HabitDraft) {
        draft.products.forEach { choice ->
            val product = requireNotNull(dao.getProduct(choice.id))
            dao.insertProductLink(HabitProductLink(id, version, product.id, product.name, product.brand, product.labelNotes, choice.usageNote.trim()))
        }
        draft.referenceIds.forEach { referenceId ->
            val reference = requireNotNull(dao.getReference(referenceId))
            dao.insertReferenceLink(HabitReferenceLink(id, version, reference.id, reference.title, reference.content, reference.url, reference.sourceDay))
        }
    }
}
