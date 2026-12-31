package com.sztu.life.timetable.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.draw.clip
import top.yukonga.miuix.kmp.basic.CardDefaults
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ovolife.app.R
import com.ovolife.app.templateApp
import com.ovolife.app.ui.LocalUiMode
import com.ovolife.app.ui.UiMode
import com.ovolife.app.ui.component.material.SegmentedColumn
import com.ovolife.app.ui.component.material.SegmentedDropdownItem
import com.ovolife.app.ui.component.material.SegmentedListItem
import com.ovolife.app.ui.navigation3.LocalNavigator
import com.ovolife.app.ui.navigation3.Route
import com.ovolife.app.ui.util.LocalPageBackdrop
import com.sztu.life.net.SessionExpiredException
import com.sztu.life.timetable.importer.TrainingPlanParser
import com.sztu.life.timetable.importer.TrainingPlanParser.Entry
import com.sztu.life.timetable.importer.TrainingPlanParser.Requirement
import com.sztu.life.ui.AppDialog
import com.sztu.life.ui.AppDialogActions
import com.sztu.life.ui.PageSpinner
import com.sztu.life.ui.PageText
import com.sztu.life.ui.PageStatusPrompt
import com.sztu.life.ui.rememberPageColors
import kotlinx.coroutines.CancellationException
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference
import top.yukonga.miuix.kmp.preference.ArrowPreference

private sealed interface PlanState {
    data object Loading : PlanState
    data object SignIn : PlanState
    data object Failed : PlanState
    data class Ready(val plan: TrainingPlanParser.Plan) : PlanState
}

@Composable
internal fun TrainingPlanPage(loginBusy: Boolean, onSignIn: () -> Unit) {
    val nav = LocalNavigator.current
    val services = templateApp.services
    val importer = services.timetableImporter
    val activity = androidx.activity.compose.LocalActivity.current
    var reload by remember { mutableIntStateOf(0) }
    val state by produceState<PlanState>(PlanState.Loading, importer, reload) {
        value = PlanState.Loading
        value = try {
            services.readAcademicPage(activity) { importer.loadTrainingPlan() }?.let { PlanState.Ready(it) } ?: PlanState.Failed
        } catch (error: CancellationException) {
            throw error
        } catch (_: SessionExpiredException) {
            PlanState.SignIn
        } catch (_: Exception) {
            PlanState.Failed
        }
    }

    val back: () -> Unit = { if (nav.current() == Route.TrainingPlan) nav.pop() }
    when (val current = if (loginBusy) PlanState.Loading else state) {
        is PlanState.Ready -> {
            DisposableEffect(nav) { onDispose { nav.blockDismissal(Route.TrainingPlan, false) } }
            TrainingPlanContent(current.plan.entries, back, incomplete = !current.plan.complete, onOverlayChanged = {
                nav.blockDismissal(Route.TrainingPlan, it)
            })
        }
        else -> DetailPageScaffold(stringResource(R.string.training_plan_title), back, {}) { modifier, insets, _ ->
            when (current) {
                PlanState.Loading -> Box(modifier.padding(insets).progressSemantics(), contentAlignment = Alignment.Center) { PageSpinner(28.dp) }
                PlanState.Failed -> AcademicLoadError(stringResource(R.string.training_plan_failed), modifier.padding(insets)) {
                    reload++
                }
                PlanState.SignIn -> AcademicSignInPrompt(
                    Icons.Rounded.CalendarMonth, stringResource(R.string.training_plan_title),
                    onSignIn, modifier.padding(insets),
                )
                is PlanState.Ready -> Unit
            }
        }
    }
}

@Composable
internal fun TrainingPlanContent(
    courses: List<Entry>,
    onBack: () -> Unit,
    incomplete: Boolean = false,
    onOverlayChanged: (Boolean) -> Unit = {},
) {
    var selection by remember { mutableStateOf<Entry?>(null) }
    var showDetail by remember { mutableStateOf(false) }
    var searchVisible by remember { mutableStateOf(false) }
    val browseState = rememberLazyListState()
    val terms = remember(courses) { courses.map(Entry::term).distinct().sortedDescending() }
    var term by rememberSaveable { mutableStateOf<String?>(null) }
    var requirementIndex by rememberSaveable { mutableIntStateOf(0) }
    val requirement = Requirement.entries.getOrElse(requirementIndex) { Requirement.ALL }
    val selectedTerm = term?.takeIf(terms::contains)
    val closeDetail = { showDetail = false }
    val details: (Entry) -> Unit = { entry ->
        selection = entry
        showDetail = true
    }
    SideEffect { onOverlayChanged(searchVisible || showDetail) }

    TrainingPlanSearchLayout(
        browseState = browseState,
        detailOpen = showDetail,
        onBack = onBack,
        onSearchVisible = { searchVisible = it },
        content = { modifier, insets ->
            TrainingPlanList(courses, modifier, insets, browseState, selectedTerm, requirement, incomplete = incomplete, filters = {
                TrainingPlanFilters(
                    terms, terms.indexOf(selectedTerm) + 1, requirement.ordinal,
                    selectTerm = {
                        term = terms.getOrNull(it - 1)
                        browseState.requestScrollToItem(0)
                    },
                    selectRequirement = {
                        requirementIndex = it
                        browseState.requestScrollToItem(0)
                    },
                )
            }, onCourse = details)
        },
        results = { query, searchState, padding ->
            val focus = LocalFocusManager.current
            val keyboard = LocalSoftwareKeyboardController.current
            TrainingPlanList(courses, Modifier.fillMaxSize(), padding, searchState,
                selectedTerm, requirement, query = query, incomplete = incomplete) {
                focus.clearFocus()
                keyboard?.hide()
                details(it)
            }
        },
    )
    BackHandler(enabled = showDetail, onBack = closeDetail)
    selection?.let { entry ->
        TrainingPlanDetail(entry, showDetail, closeDetail) { if (!showDetail) selection = null }
    }
}

@Composable
internal fun AcademicSignInPrompt(icon: ImageVector, feature: String, onSignIn: () -> Unit, modifier: Modifier) {
    PageStatusPrompt(
        colors = rememberPageColors(),
        icon = icon,
        title = stringResource(R.string.academic_sign_in_required),
        subtitle = stringResource(R.string.academic_sign_in_to_view, feature),
        action = stringResource(R.string.login_form_title_timetable),
        onClick = onSignIn,
        modifier = modifier.padding(horizontal = 16.dp),
    )
}

@Composable
internal fun AcademicLoadError(title: String, modifier: Modifier, retry: () -> Unit) {
    PageStatusPrompt(
        colors = rememberPageColors(),
        icon = Icons.Rounded.Refresh,
        title = title,
        subtitle = stringResource(R.string.academic_load_error_hint),
        action = stringResource(R.string.training_plan_retry),
        onClick = retry,
        modifier = modifier.padding(horizontal = 16.dp),
        failure = true,
    )
}

@Composable
private fun TrainingPlanList(
    entries: List<Entry>, modifier: Modifier, insets: PaddingValues, listState: LazyListState,
    selectedTerm: String?, requirement: Requirement, query: String = "",
    incomplete: Boolean = false,
    filters: (@Composable () -> Unit)? = null, onCourse: (Entry) -> Unit,
) {
    val miuix = LocalUiMode.current == UiMode.Miuix
    val groups = remember(entries, selectedTerm, requirement, query) {
        TrainingPlanParser.filter(entries, selectedTerm, requirement, query).groupBy(Entry::term).entries.toList()
    }
    val inset = if (miuix) 12.dp else 16.dp
    LazyColumn(
        modifier, state = listState,
        contentPadding = PaddingValues(
            start = inset, end = inset,
            top = insets.calculateTopPadding() + 8.dp, bottom = insets.calculateBottomPadding() + 24.dp,
        ),
    ) {
        if (incomplete) item("incomplete") {
            PageText(
                stringResource(R.string.training_plan_incomplete),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                color = rememberPageColors().onSurfaceVariant,
            )
        }
        if (filters != null) item("filters") { Box(Modifier.padding(bottom = if (miuix) 8.dp else 6.dp)) { filters() } }
        if (groups.isEmpty() && query.isBlank()) item("empty") {
            PageText(stringResource(if (entries.isEmpty()) R.string.training_plan_empty else R.string.training_plan_no_match),
                modifier = Modifier.fillMaxWidth().padding(20.dp), color = rememberPageColors().onSurfaceVariant,
                textAlign = TextAlign.Center)
        }
        groups.forEach { (semester, courses) ->
            item(key = "term:$semester", contentType = "term") {
                if (miuix) SmallTitle(text = semester)
                else Text(
                    semester, style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 16.dp, top = 4.dp, bottom = 8.dp),
                )
            }
            itemsIndexed(courses, key = { index, _ -> "course:$semester:$index" }, contentType = { _, _ -> "course" }) { index, entry ->
                val first = index == 0
                val last = index == courses.lastIndex
                val rowModifier = Modifier.fillMaxWidth().padding(bottom = if (last) (if (miuix) 8.dp else 6.dp) else 0.dp)
                if (miuix) {
                    val top = if (first) CardDefaults.CornerRadius else 0.dp
                    val bottom = if (last) CardDefaults.CornerRadius else 0.dp
                    val shape = RoundedCornerShape(top, top, bottom, bottom)
                    ArrowPreference(
                        title = entry.name,
                        modifier = rowModifier.clip(shape).background(CardDefaults.defaultColors().color),
                        summary = entry.details.code.takeIf(String::isNotBlank),
                        endActions = { TrainingPlanCourseFacts(entry) },
                        onClick = { onCourse(entry) },
                    )
                } else {
                    val base = MaterialTheme.shapes.large
                    val square = CornerSize(0.dp)
                    val shape = base.copy(
                        topStart = if (first) base.topStart else square,
                        topEnd = if (first) base.topEnd else square,
                        bottomStart = if (last) base.bottomStart else square,
                        bottomEnd = if (last) base.bottomEnd else square,
                    )
                    Surface(modifier = rowModifier, color = MaterialTheme.colorScheme.surfaceContainer, shape = shape) {
                        Column {
                            if (!first) ScheduleRowDivider()
                            ScheduleMaterialRow(grouped = false) { colors ->
                                val code = entry.details.code.takeIf(String::isNotBlank)
                                SegmentedListItem(
                                    colors = colors, onClick = { onCourse(entry) },
                                    headlineContent = { Text(entry.name) },
                                    supportingContent = code?.let { value -> @Composable { Text(value) } },
                                    trailingContent = {
                                        Row(verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            TrainingPlanCourseFacts(entry)
                                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TrainingPlanCourseFacts(entry: Entry) {
    val credits = entry.details.credits.takeIf(String::isNotBlank)
        ?.let { stringResource(R.string.training_plan_credit_value, it) }.orEmpty()
    if (entry.details.attribute.isBlank() && credits.isBlank()) return
    val color = rememberPageColors().onSurfaceVariant
    Column(Modifier.widthIn(max = 108.dp), horizontalAlignment = Alignment.End) {
        for (value in listOf(entry.details.attribute, credits)) {
            if (value.isNotBlank()) {
                PageText(value, color = color, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun TrainingPlanFilters(
    terms: List<String>, termIndex: Int, requirementIndex: Int,
    selectTerm: (Int) -> Unit, selectRequirement: (Int) -> Unit,
) {
    val termTitle = stringResource(R.string.training_plan_term)
    val typeTitle = stringResource(R.string.course_detail_attribute)
    val termLabels = listOf(stringResource(R.string.training_plan_all_terms)) + terms
    val typeLabels = listOf(
        stringResource(R.string.training_plan_all_types),
        stringResource(R.string.training_plan_required),
        stringResource(R.string.training_plan_elective),
    )
    if (LocalUiMode.current == UiMode.Miuix) {
        val backdrop = LocalPageBackdrop.current
        Card(Modifier.fillMaxWidth()) {
            GlassDropdownPreference(backdrop = backdrop, title = termTitle, items = termLabels,
                selectedIndex = termIndex, onSelectedIndexChange = selectTerm)
            GlassDropdownPreference(backdrop = backdrop, title = typeTitle, items = typeLabels,
                selectedIndex = requirementIndex, onSelectedIndexChange = selectRequirement)
        }
    } else {
        SegmentedColumn(content = listOf(
            { SegmentedDropdownItem(title = termTitle, items = termLabels, selectedIndex = termIndex, onItemSelected = selectTerm) },
            { SegmentedDropdownItem(title = typeTitle, items = typeLabels, selectedIndex = requirementIndex, onItemSelected = selectRequirement) },
        ))
    }
}

@Composable
private fun TrainingPlanDetail(entry: Entry, show: Boolean, close: () -> Unit, onFinished: () -> Unit) {
    AppDialog(show, title = entry.name, onDismissRequest = close, onDismissFinished = onFinished) {
        val colors = rememberPageColors()
        Column(Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = 420.dp)
            .verticalScroll(rememberScrollState())) {
            for ((label, value) in entry.fields) {
                DetailRow(label, value.ifBlank { "—" }, colors)
            }
        }
        AppDialogActions(confirmText = stringResource(R.string.dialog_close), onConfirm = close)
    }
}
