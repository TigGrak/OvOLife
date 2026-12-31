package com.sztu.life.timetable.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.ovolife.app.R
import com.ovolife.app.ui.navigation3.LocalNavigator
import com.ovolife.app.ui.navigation3.Navigator
import com.ovolife.app.ui.navigation3.Route
import com.sztu.life.SztuServices
import com.sztu.life.timetable.domain.*
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

internal const val SCHEDULE_EDITOR_RESULT = "timetable_personal_schedule_saved_date"

private enum class TextEntry { Name, Note }
private data class ReviewInput(val schedule: PersonalSchedule, val draft: EventDraft, val remove: Boolean)

private val planSaver = Saver<SchedulePlan, String>(
    save = { Json.encodeToString(SchedulePlan.serializer(), it) },
    restore = { Json.decodeFromString(SchedulePlan.serializer(), it) },
)

@Composable
fun ScheduleEditorPage(services: SztuServices, route: Route.ScheduleEditor, predictiveBack: Boolean) {
    val navigator = LocalNavigator.current
    val reviewHost = LocalScheduleReviewHost.current
    DisposableEffect(reviewHost, route) {
        onDispose {
            reviewHost.detach(route)
            if (route !in navigator.backStack) reviewHost.forget(route)
        }
    }
    val store = services.personalScheduleStore
    // Freeze the source while editing. Revalidate it inside the atomic write.
    val source = remember(route) { services.timetableStore.timetable.value }
    val local = remember(route) { store.state.value }
    val window = remember(route) {
        ScheduleWindow.of(source, services.featurePreferences.values.value.semesterStartFor(source), local, WeekMath.today())
    }
    val openedFromCourse = route.courseId.isNotEmpty()
    val draft = local.draft?.takeIf { !openedFromCourse && (route.eventId.isEmpty() || it.eventId == route.eventId) }
    val eventId = draft?.eventId ?: route.eventId
    val event = local.events.find { it.id == eventId }
    val id = rememberSaveable(route) { event?.id ?: UUID.randomUUID().toString() }
    val family = remember(route) { scheduleFamily(source, local, window, route, event) }
    val focus = family.focus
    val item = family.item
    val course = item?.course
    val isCourse = course != null
    val sameEvents = family.events
    val eventIds = sameEvents.mapTo(mutableSetOf()) { it.id }.ifEmpty { setOf(id) }
    val group = family.group
    val targetOccurrence = remember(route) {
        focus?.let { ref ->
            OccurrenceLedger.open(source, local, window).rows(group?.courses, eventIds).singleOrNull { it.ref == ref }
        }
    }
    val liveSource by services.timetableStore.timetable.collectAsState()
    val unavailable = !liveSource.canManagePersonalSchedule() ||
        (openedFromCourse && group == null) || (eventId.isNotEmpty() && event == null)
    val original = remember(route) {
        val day = WeekMath.parseDate(route.date)?.takeIf(window::includes) ?: window.firstMonday
        val plan = combinedRules(group, sameEvents, window)
            ?: SchedulePlan(setOf(window.weekOf(day)), listOf(WeeklySlot(day.dayOfWeek.ordinal + 1, ScheduleTime(540, 600))))
        EventDraft(eventId, item?.name ?: event?.name.orEmpty(), item?.room ?: event?.room.orEmpty(),
            targetOccurrence?.current?.note ?: item?.note ?: event?.note.orEmpty(), plan)
    }
    val initial = draft ?: original
    val restored = remember(route) { reviewHost.resume(route, source.accountScope, initial) }
    var name by rememberSaveable(route) { mutableStateOf(restored.name) }
    var note by rememberSaveable(route) { mutableStateOf(restored.note) }
    var textEntry by rememberSaveable(route) { mutableStateOf(TextEntry.Name) }
    var showingTextEntry by rememberSaveable(route) { mutableStateOf(false) }
    val textInput = rememberTextFieldState()
    var textEntryOriginal by rememberSaveable(route) { mutableStateOf("") }

    fun openTextEntry(entry: TextEntry) {
        textEntryOriginal = if (entry == TextEntry.Name) name else note
        textInput.setTextAndPlaceCursorAtEnd(textEntryOriginal)
        textEntry = entry
        showingTextEntry = true
    }
    var plan by rememberSaveable(route, stateSaver = planSaver) { mutableStateOf(restored.plan) }
    var confirmLeave by rememberSaveable { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    var lastComputedReview by remember(route) { mutableStateOf<Pair<ReviewInput, ScheduleReviewResult>?>(null) }
    val displayed by store.state.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val form = EventDraft(eventId, name, initial.room, note, plan)
    SideEffect { reviewHost.track(route, source.accountScope, initial, form) }
    val dirty = !form.sameEditorContent(initial)
    val noteChanged = form.note.trim() != initial.note.trim()
    val exclusivelyNote = targetOccurrence != null && noteChanged && form.copy(note = initial.note).sameEditorContent(initial)
    val duplicate = remember(source, displayed, form.name, sameEvents, isCourse) {
        if (isCourse) null else existingSchedule(source, displayed, form.name, sameEvents.mapTo(mutableSetOf()) { it.id })
    }
    val validPlan = !unavailable && plan.validFor(window)
    val valid = form.name.isNotBlank() && validPlan && duplicate == null
    val canRemove = event != null || group != null
    // Resolve each teaching week once outside the UI thread, not on each drag sample.
    val schedule by produceState<Map<Int, List<ScheduleItem>>?>(null, source, displayed, window) {
        value = withContext(Dispatchers.Default) {
            ScheduleResolver.schedule(source, displayed, window)
        }
    }
    val conflicts = remember(schedule, plan, validPlan) {
        val weeks = schedule
        if (validPlan && weeks != null) findPlanConflicts(plan, eventIds, group?.courses, weeks::getValue) else emptyList()
    }
    val conflictSummary = localizedScheduleConflicts(conflicts)

    fun leave() {
        if (saving || reviewHost.visibleFor(route)) return
        if (dirty) confirmLeave = true else navigator.pop()
    }
    val reviewing = reviewHost.visibleFor(route)
    val blockBack = dirty || saving || reviewing || confirmLeave || showingTextEntry
    ScheduleBackGuard(navigator, route, blockBack, predictiveBack, modalOwnsBack = showingTextEntry || reviewing) {
        if (confirmLeave) confirmLeave = false else leave()
    }

    fun edited(value: PersonalSchedule, remove: Boolean): PersonalSchedule {
        if (exclusivelyNote && !remove) {
            return value.saveOccurrenceNote(source, window, requireNotNull(targetOccurrence), form.note)
        }
        // A note entered from a timetable card belongs to that one occurrence.
        // Keep shared course and event notes out of the group write.
        val groupForm = if (targetOccurrence != null) form.copy(note = original.note) else form
        var next = if (group != null) value.editGroup(source, window, group, original, groupForm, reset = remove) else value
        if (sameEvents.isNotEmpty() && (!isCourse || !remove)) {
            next = next.editCombinedEvents(source, window, sameEvents, group?.rows?.size ?: 0, original, groupForm, remove)
        } else if (!isCourse) {
            next = next.editEvent(source, window, id, groupForm.takeUnless { remove })
        }
        if (!remove && noteChanged && targetOccurrence != null) {
            val current = OccurrenceLedger.open(source, value, window).rows(group?.courses, eventIds)
                .singleOrNull { it.ref == targetOccurrence.ref } ?: targetOccurrence
            next = next.saveOccurrenceNote(source, window, current, form.note)
        }
        if (draft != null || value.draft?.eventId in eventIds) next = next.copy(draft = null)
        return if (!remove && !ScheduleWindow.hasOfficialAnchor(source, services.featurePreferences.values.value.semesterStartFor(source))) {
            next.copy(standaloneFirstMonday = window.firstMonday.toString())
        } else next
    }

    fun persist(
        exit: Boolean = false,
        keepDraft: Boolean = false,
        remove: Boolean = false,
        expected: PersonalSchedule = displayed,
        prepared: PersonalSchedule? = null,
        review: ScheduleReviewSession? = null,
    ) {
        if (saving || (!exit && (unavailable || (!remove && !valid)))) {
            review?.saving = false
            review?.failed = true
            return
        }
        confirmLeave = false
        if (exit && (isCourse || (!keepDraft && draft == null))) {
            navigator.pop()
            return
        }
        saving = true
        error = false
        scope.launch {
            val saved = store.update { value ->
                if (exit) {
                    check(value.draft == local.draft)
                    return@update value.copy(draft = form.takeIf { keepDraft })
                }
                val latest = services.timetableStore.timetable.value
                val semester = services.featurePreferences.values.value.semesterStartFor(latest)
                val currentWindow = ScheduleWindow.of(latest, semester, value, WeekMath.today())
                check(window == currentWindow && latest.canManagePersonalSchedule())
                check(source == latest && value == expected)
                prepared ?: edited(value, remove)
            }
            if (!saved) {
                saving = false
                if (review == null) error = true
                else {
                    // The same preview stays open and available; never navigate on failure.
                    review.saving = false
                    review.failed = true
                }
            } else if (exit) {
                if (navigator.current() == route) navigator.pop()
            } else {
                services.refreshPersonalScheduleSurfaces()
                val day = when {
                    exclusivelyNote && !remove -> route.date
                    !remove -> form.plan.firstDate(window).toString()
                    course != null -> ScheduleResolver.originalPlan(course, window).firstDate(window).toString()
                    else -> route.date
                }
                if (review != null) reviewHost.dismiss(review, committed = true)
                if (navigator.current() == route) navigator.setResult(SCHEDULE_EDITOR_RESULT, day)
            }
        }
    }

    fun openReview(remove: Boolean) {
        if (saving || reviewHost.visibleFor(route)) return
        val inputs = ReviewInput(displayed, form, remove)
        val request = ScheduleReviewSession(route, remove, isCourse,
            conflictSummary.takeIf { conflicts.isNotEmpty() }.orEmpty()) { session, result ->
            persist(remove = remove, expected = inputs.schedule, prepared = result.next, review = session)
        }
        reviewHost.present(request)
        val cached = lastComputedReview
        if (cached?.first == inputs) {
            request.preview = cached.second
            return
        }
        request.previewJob = scope.launch {
            try {
                val review = withContext(Dispatchers.Default) {
                    val after = edited(inputs.schedule, remove)
                    fun ours(item: ScheduleItem) = item.course in group?.courses.orEmpty() || item.eventId in eventIds
                    val before = ScheduleResolver.schedule(source, inputs.schedule, window).values.flatten().filter(::ours)
                    val next = ScheduleResolver.schedule(source, after, window).values.flatten().filter(::ours)
                    ScheduleReviewResult(scheduleDelta(before, next, window), after)
                }
                if (reviewHost.active === request && request.visible) {
                    lastComputedReview = inputs to review
                    request.preview = review
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (request.visible) request.failed = true
            }
        }
    }

    val canViewOccurrences = !unavailable && (group != null || event != null)
    val ledger by produceState<OccurrenceLedger?>(null, displayed, source, window, canViewOccurrences) {
        if (displayed.occurrenceEdits.isNotEmpty()) value = withContext(Dispatchers.Default) {
            OccurrenceLedger.open(source, displayed, window)
        }
    }
    val title = course?.name ?: stringResource(when {
        isCourse -> R.string.schedule_edit_course
        event != null -> R.string.schedule_edit_event
        else -> R.string.schedule_add
    })
    val removeTitle = stringResource(if (isCourse) R.string.schedule_restore else R.string.schedule_delete)
    val canSave = valid && schedule != null && (!form.sameEditorContent(original) || draft != null) && !saving
    ScheduleFormPage(title, ::leave, canSave, {
        if (exclusivelyNote) persist() else openReview(remove = false)
    }) {
        if (unavailable) {
            EditorHint(stringResource(R.string.schedule_unavailable), true)
        } else {
            if (canViewOccurrences) {
                EditorGroup(stringResource(R.string.schedule_occurrences)) {
                    EditorRow(stringResource(R.string.schedule_view_weeks),
                        focus?.let { stringResource(R.string.schedule_located_occurrence, route.date, it.time.label()) }.orEmpty(),
                        if (!saving) { { navigator.push(Route.ScheduleOccurrences(route)) } } else null)
                }
            }
            ledger?.let { PendingScheduleChanges(it, displayed.events) }
            var lastNamed by remember { mutableStateOf<Pair<ExistingSchedule, String>?>(null) }
            if (duplicate != null) SideEffect { lastNamed = duplicate to form.name.trim() }
            ScheduleAnimated(duplicate != null) {
                val record = duplicate ?: lastNamed?.first
                val displayName = if (duplicate != null) form.name.trim() else lastNamed?.second.orEmpty()
                if (record != null) EditorGroup(stringResource(R.string.schedule_same_name_found)) {
                    EditorRow(stringResource(R.string.schedule_open_existing, displayName),
                        stringResource(R.string.schedule_same_name_summary)) {
                        val target = record.course
                        if (record.eventId != null) {
                            navigator.push(Route.ScheduleEditor(route.date, eventId = record.eventId))
                        } else if (target != null) {
                            val week = ScheduleResolver.originalPlan(target, window).weeks.minOrNull()
                            if (week != null) navigator.push(Route.ScheduleEditor(route.date, courseId = target.id, week = week))
                        }
                    }
                }
            }
            EditorGroup(stringResource(R.string.schedule_group_details)) {
                if (!isCourse) {
                    EditorRow(stringResource(R.string.schedule_name) + " *",
                        name.ifBlank { stringResource(R.string.schedule_value_none) },
                        if (saving) null else { { openTextEntry(TextEntry.Name) } })
                }
                if (!isCourse || targetOccurrence != null) {
                    if (!isCourse) ScheduleRowDivider()
                    EditorRow(stringResource(R.string.schedule_note_updated),
                        note.ifBlank { stringResource(R.string.schedule_value_none) },
                        if (saving) null else { { openTextEntry(TextEntry.Note) } })
                }
            }
            EditorGroup(stringResource(R.string.schedule_slots) + " *", groupedRows = false) {
                val rowCount = (group?.rows?.size ?: 0) + sameEvents.size
                RuleList(plan, window.maxWeek, !saving, 0.takeIf { rowCount > 0 }, { row ->
                    row?.let {
                        group?.rows?.getOrNull(it)?.room ?: sameEvents.getOrNull(it - (group?.rows?.size ?: 0))?.room
                    } ?: form.room
                }) { plan = plan.rules(it, rowCount) }
            }
            val invalidTime = plan.slots.any { !it.time.isValid }
            ScheduleAnimated(invalidTime) { ConflictNotice(stringResource(R.string.schedule_invalid_time)) }
            ScheduleAnimated(!invalidTime && plan.overlaps) {
                val overlapWeeks = plan.weeks.filter { week ->
                    val sameWeek = plan.slotsIn(week)
                    sameWeek.indices.any { i -> (0 until i).any { j ->
                        sameWeek[i].weekday == sameWeek[j].weekday && sameWeek[i].time.overlaps(sameWeek[j].time)
                    } }
                }.toSet()
                ConflictNotice(stringResource(R.string.schedule_rule_overlap) + " · " +
                    stringResource(R.string.course_detail_weeks_label, weekRanges(overlapWeeks)))
            }
            var lastConflict by remember { mutableStateOf("") }
            if (conflicts.isNotEmpty()) SideEffect { lastConflict = conflictSummary }
            ScheduleAnimated(conflicts.isNotEmpty()) {
                ConflictNotice(stringResource(R.string.schedule_conflict_summary, lastConflict))
            }
            if (canRemove) EditorGroup(stringResource(R.string.schedule_group_actions), groupedRows = false) {
                EditorAction(removeTitle, isCourse, !saving) { openReview(remove = true) }
            }
        }
        ScheduleAnimated(error) { EditorHint(stringResource(R.string.schedule_save_failed), true) }
    }

    val editingName = textEntry == TextEntry.Name
    ScheduleTextInputCard(
        show = showingTextEntry,
        title = stringResource(if (editingName) R.string.schedule_name else R.string.schedule_note_updated),
        state = textInput,
        previous = textEntryOriginal,
        isName = editingName,
        onDismiss = { showingTextEntry = false },
        onApply = {
            if (editingName) name = it else note = it
            showingTextEntry = false
        },
    )

    val close = { confirmLeave = false }
    ScheduleDialog(
        show = confirmLeave,
        title = stringResource(if (isCourse) R.string.schedule_exit_course else R.string.schedule_stash),
        onDismissRequest = close,
    ) {
        ScheduleDialogActions(
            stringResource(R.string.schedule_yes), { persist(exit = true, keepDraft = true) },
            stringResource(R.string.schedule_no), { if (isCourse) close() else persist(exit = true) },
        )
    }
}

@Composable
internal fun ScheduleBackGuard(
    navigator: Navigator, key: Route, blocked: Boolean, predictiveBack: Boolean,
    modalOwnsBack: Boolean = false, onBack: () -> Unit,
) {
    SideEffect { navigator.blockDismissal(key, blocked) }
    DisposableEffect(navigator, key) { onDispose { navigator.blockDismissal(key, false) } }
    // A clean page must not claim Android back: NavDisplay handles progress, abort
    // and the eventual pop. When disabled in Theme Settings, consume a discrete back.
    BackHandler(
        enabled = navigator.current() == key && !modalOwnsBack && (blocked || !predictiveBack),
        onBack = onBack,
    )
}

private data class ScheduleFamily(
    val focus: OccurrenceRef?, val item: ScheduleItem?, val group: CourseGroup?, val events: List<PersonalEvent>,
)

private fun scheduleFamily(
    source: com.sztu.life.timetable.model.Timetable, local: PersonalSchedule, window: ScheduleWindow,
    route: Route.ScheduleEditor, event: PersonalEvent?,
): ScheduleFamily {
    val focus = runCatching { Json.decodeFromString(OccurrenceRef.serializer(), route.occurrence) }.getOrNull()
    val item = if (route.courseId.isNotEmpty()) {
        val originalWeek = focus?.date?.let(WeekMath::parseDate)?.let(window::weekOf) ?: route.week
        val slots = ScheduleResolver.sourceWeek(source, local, window, originalWeek)
        slots.firstOrNull { focus != null && it.occurrence == focus }
            ?: slots.firstOrNull { it.course?.id == route.courseId && it.courseKey != null }
            ?: ScheduleResolver.sourceWeek(source, PersonalSchedule(), window, originalWeek)
                .firstOrNull { it.course?.id == route.courseId && it.courseKey != null }
    } else if (event != null) {
        existingSchedule(source, PersonalSchedule(), event.name)?.course?.let { row ->
            val week = ScheduleResolver.originalPlan(row, window).weeks.minOrNull() ?: return@let null
            ScheduleResolver.sourceWeek(source, PersonalSchedule(), window, week).firstOrNull { it.course == row }
        }
    } else null
    val group = item?.let { CourseGroup.open(source, window, local, it) }
    val name = item?.course?.name ?: event?.name
    val events = if (name == null) emptyList() else local.events.filter { sameScheduleName(it.name, name) }
    return ScheduleFamily(focus, item, group, events)
}

@Composable
internal fun ScheduleOccurrencesPage(services: SztuServices, route: Route.ScheduleOccurrences, predictiveBack: Boolean) {
    val navigator = LocalNavigator.current
    val store = services.personalScheduleStore
    val source = remember(route) { services.timetableStore.timetable.value }
    val local by store.state.collectAsState()
    val liveSource by services.timetableStore.timetable.collectAsState()
    val window = remember(route) {
        ScheduleWindow.of(source, services.featurePreferences.values.value.semesterStartFor(source), local, WeekMath.today())
    }
    val family = remember(route, local.events, local.coursePlans) {
        scheduleFamily(source, local, window, route.editor, local.events.find { it.id == route.editor.eventId })
    }
    val eventIds = remember(family.events) { family.events.mapTo(mutableSetOf()) { it.id } }
    val available = liveSource == source && liveSource.canManagePersonalSchedule() && (family.group != null || eventIds.isNotEmpty())
    val ledger by produceState<OccurrenceLedger?>(null, local, available) {
        if (available) value = withContext(Dispatchers.Default) { OccurrenceLedger.open(source, local, window) }
    }
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    var showingDialog by remember { mutableStateOf(false) }

    fun leave() { if (!saving && !showingDialog) navigator.pop() }
    // Dialogs themselves own Android back; use the guard only to disable the app swipe.
    SideEffect { navigator.blockDismissal(route, showingDialog || saving) }
    DisposableEffect(navigator, route) { onDispose { navigator.blockDismissal(route, false) } }
    BackHandler(enabled = navigator.current() == route && !showingDialog && (saving || !predictiveBack), onBack = ::leave)
    ScheduleFormPage(stringResource(R.string.schedule_view_weeks), ::leave, false, {}) {
        val data = ledger
        if (!available) EditorHint(stringResource(R.string.schedule_unavailable), true)
        else if (data == null) EditorHint(stringResource(R.string.schedule_loading))
        else OccurrenceEditor(data, family.group?.courses, eventIds, family.focus, window, !saving, { showingDialog = it }) { active, changes ->
            if (saving || changes.isEmpty()) return@OccurrenceEditor
            val expected = store.state.value
            val proposed = active.result(changes)
            saving = true
            error = false
            scope.launch {
                val saved = store.update { value ->
                    val latest = services.timetableStore.timetable.value
                    check(latest == source && value == expected && latest.canManagePersonalSchedule())
                    check(active.hasSameEdits(value.occurrenceEdits))
                    value.copy(occurrenceEdits = proposed)
                }
                error = !saved
                if (saved) services.refreshPersonalScheduleSurfaces()
                saving = false
            }
        }
        ScheduleAnimated(error) { EditorHint(stringResource(R.string.schedule_save_failed), true) }
    }
}
