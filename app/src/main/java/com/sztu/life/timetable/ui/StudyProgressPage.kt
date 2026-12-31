package com.sztu.life.timetable.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.os.ConfigurationCompat
import com.ovolife.app.R
import com.ovolife.app.templateApp
import com.ovolife.app.ui.LocalUiMode
import com.ovolife.app.ui.UiMode
import com.ovolife.app.ui.component.material.SegmentedListItem
import com.ovolife.app.ui.navigation3.LocalNavigator
import com.ovolife.app.ui.navigation3.Route
import com.sztu.life.net.SessionExpiredException
import com.sztu.life.timetable.model.StudyProgress
import com.sztu.life.ui.PageSpinner
import com.sztu.life.ui.PageText
import com.sztu.life.ui.rememberPageColors
import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Locale
import kotlinx.coroutines.CancellationException
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator as MiuixCircularProgress
import top.yukonga.miuix.kmp.basic.HorizontalDivider as MiuixDivider
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator as MiuixLinearProgress
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme

private sealed interface ProgressState {
    data object Loading : ProgressState
    data object SignIn : ProgressState
    data object Failed : ProgressState
    data class Ready(val report: StudyProgress) : ProgressState
}

@Composable
internal fun StudyProgressPage(loginBusy: Boolean, onSignIn: () -> Unit) {
    val services = templateApp.services
    val activity = androidx.activity.compose.LocalActivity.current
    val nav = LocalNavigator.current
    val reload = remember { mutableIntStateOf(0) }
    val back = { if (nav.current() == Route.StudyProgress) nav.pop(); Unit }
    val state by produceState<ProgressState>(ProgressState.Loading, services, reload.intValue) {
        value = ProgressState.Loading
        value = try {
            val report = services.readAcademicPage(activity) { services.timetableImporter.loadStudyProgress() }
            if (report == null) ProgressState.Failed else ProgressState.Ready(report)
        } catch (error: CancellationException) {
            throw error
        } catch (_: SessionExpiredException) {
            ProgressState.SignIn
        } catch (_: Exception) {
            ProgressState.Failed
        }
    }
    DetailPageScaffold(stringResource(R.string.study_progress_title), back, {}) { modifier, insets, _ ->
        when (val current = if (loginBusy) ProgressState.Loading else state) {
            ProgressState.Loading -> Box(modifier.padding(insets).progressSemantics(), contentAlignment = Alignment.Center) { PageSpinner(28.dp) }
            ProgressState.SignIn -> AcademicSignInPrompt(
                Icons.Rounded.Dashboard, stringResource(R.string.study_progress_title),
                onSignIn, modifier.padding(insets),
            )
            ProgressState.Failed -> AcademicLoadError(stringResource(R.string.study_progress_failed), modifier.padding(insets)) {
                reload.intValue++
            }
            is ProgressState.Ready -> ProgressReport(current.report, modifier, insets)
        }
    }
}

@Composable
private fun ProgressMessage(modifier: Modifier, message: String) {
    Box(modifier, contentAlignment = Alignment.Center) {
        PageText(message, Modifier.padding(24.dp), color = rememberPageColors().onSurfaceVariant,
            textAlign = TextAlign.Center)
    }
}

@Composable
private fun ProgressReport(report: StudyProgress, modifier: Modifier, insets: PaddingValues) {
    if (report.total == null && report.categories.isEmpty() && report.coverage == null) {
        ProgressMessage(modifier.padding(insets), stringResource(R.string.study_progress_empty))
        return
    }
    val miuix = LocalUiMode.current == UiMode.Miuix
    val gutter = if (miuix) 12.dp else 16.dp
    val firstCategory = report.categories.firstOrNull()
    LazyColumn(
        modifier,
        contentPadding = PaddingValues(start = gutter, end = gutter, top = insets.calculateTopPadding() + 8.dp,
            bottom = insets.calculateBottomPadding() + 24.dp),
        verticalArrangement = Arrangement.spacedBy(if (miuix) 12.dp else 8.dp),
    ) {
        report.total?.let { total -> item("total") { ProgressOverview(total) } }
        report.coverage?.let { coverage ->
            item("coverage") {
                Column {
                    ProgressSectionTitle(stringResource(R.string.study_progress_requirements))
                    StudyCard {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            ReportText(coverage.name, ReportType.Title)
                            coverage.fraction?.let { ProgressBar(it) }
                            ReportText(stringResource(R.string.study_progress_coverage, coverage.earned, coverage.required),
                                ReportType.Label, muted = true)
                        }
                    }
                }
            }
        }
        items(report.categories, key = { "category:" + it.name }) { category ->
            Column {
                if (report.coverage == null && category === firstCategory) {
                    ProgressSectionTitle(stringResource(R.string.study_progress_requirements))
                }
                ProgressCategory(category)
            }
        }
    }
}

@Composable
private fun StudyCard(highlighted: Boolean = false, content: @Composable () -> Unit) {
    if (LocalUiMode.current == UiMode.Miuix) {
        MiuixCard(Modifier.fillMaxWidth()) { content() }
    } else {
        val scheme = MaterialTheme.colorScheme
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = if (highlighted) CardDefaults.cardColors(
                containerColor = scheme.primaryContainer, contentColor = scheme.onPrimaryContainer,
            ) else CardDefaults.cardColors(containerColor = scheme.surfaceContainer),
        ) { content() }
    }
}

@Composable
private fun ProgressSectionTitle(title: String) {
    if (LocalUiMode.current == UiMode.Miuix) {
        SmallTitle(text = title)
    } else {
        Text(title, Modifier.padding(start = 8.dp, top = 12.dp, bottom = 8.dp), style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun ProgressOverview(credits: StudyProgress.Credits) {
    val miuix = LocalUiMode.current == UiMode.Miuix
    val locale = ConfigurationCompat.getLocales(LocalConfiguration.current)[0] ?: Locale.ROOT
    val fraction = credits.fraction
    val overview = stringResource(R.string.study_progress_overview)
    val foreground = if (miuix) Color.Unspecified else MaterialTheme.colorScheme.onPrimaryContainer
    Column {
        if (miuix) ProgressSectionTitle(overview)
        StudyCard(highlighted = true) {
            Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (!miuix) ReportText(overview, ReportType.Title, color = foreground)
                        val earned = credits.earned
                        if (earned != null) {
                            ReportText(number(earned), ReportType.Hero, color = foreground)
                            ReportText(stringResource(R.string.study_progress_earned_label), ReportType.Label,
                                muted = true, color = foreground)
                        } else {
                            ReportText(stringResource(R.string.study_progress_missing_credits), ReportType.Body, color = foreground)
                        }
                    }
                    if (fraction != null) {
                        val animated = remember { Animatable(0f) }
                        LaunchedEffect(fraction) { animated.animateTo(fraction, tween(420)) }
                        Box(Modifier.size(94.dp), contentAlignment = Alignment.Center) {
                            if (miuix) {
                                MiuixCircularProgress(progress = { animated.value }, size = 94.dp, strokeWidth = 7.dp)
                            } else {
                                val scheme = MaterialTheme.colorScheme
                                CircularProgressIndicator(progress = { animated.value }, modifier = Modifier.matchParentSize(),
                                    strokeWidth = 7.dp, color = scheme.primary, trackColor = scheme.surfaceContainerHigh)
                            }
                            ReportText(
                                remember(fraction, locale) { NumberFormat.getPercentInstance(locale).format(fraction) },
                                ReportType.Value, color = foreground,
                            )
                        }
                    }
                }
                if (credits.required != null || credits.inProgress != null || credits.remaining != null) {
                    ReportDivider()
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CreditMetric(stringResource(R.string.study_progress_required_label), credits.required, foreground, Modifier.weight(1f))
                        CreditMetric(stringResource(R.string.study_progress_in_progress_label), credits.inProgress, foreground, Modifier.weight(1f))
                        CreditMetric(stringResource(R.string.study_progress_remaining_label), credits.remaining, foreground, Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun CreditMetric(label: String, value: BigDecimal?, foreground: Color, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        ReportText(value?.let { number(it) } ?: "—", ReportType.Value, color = foreground)
        ReportText(label, ReportType.Label, muted = true, color = foreground)
    }
}

@Composable
internal fun ProgressCategory(category: StudyProgress.Category) {
    var expanded by rememberSaveable(category.name) { mutableStateOf(false) }
    StudyCard {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ReportText(category.name, ReportType.Title)
            category.requirements.forEach { requirement ->
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (requirement.name.isNotBlank()) ReportText(requirement.name, ReportType.Body)
                    requirement.credits.fraction?.let { ProgressBar(it) }
                    ReportText(creditLabel(requirement.credits), ReportType.Label, muted = true)
                    val current = requirement.credits.inProgress?.takeIf { it.signum() > 0 }
                    val remaining = requirement.credits.remaining?.takeIf { it.signum() > 0 }
                    if (current != null || remaining != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (current != null) ReportText(stringResource(R.string.study_progress_in_progress, number(current)),
                                ReportType.Label, modifier = Modifier.weight(1f), muted = true)
                            if (remaining != null) ReportText(stringResource(R.string.study_progress_remaining, number(remaining)),
                                ReportType.Label, modifier = Modifier.weight(1f), muted = true)
                        }
                    }
                }
            }
        }
        if (category.pending.isNotEmpty()) {
            ReportDivider(Modifier.padding(horizontal = 16.dp))
            PendingCoursesEntry(category.pending.size, expanded, onClick = { expanded = !expanded })
            AnimatedVisibility(expanded, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    category.pending.forEach { item ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                ReportText(item.name, ReportType.Body)
                                if (item.code.isNotBlank()) ReportText(item.code, ReportType.Label, muted = true)
                            }
                            item.credits?.let {
                                ReportText(stringResource(R.string.training_plan_credit_value, number(it)),
                                    ReportType.Label, modifier = Modifier.widthIn(max = 95.dp), muted = true)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PendingCoursesEntry(count: Int, expanded: Boolean, onClick: () -> Unit) {
    val label = stringResource(R.string.study_progress_pending_courses, count)
    val description = stringResource(if (expanded) R.string.schedule_rule_expanded else R.string.schedule_rule_collapsed)
    val row = Modifier.fillMaxWidth().semantics { stateDescription = description }
    val rotation by animateFloatAsState(if (expanded) 180f else 0f, label = "pending courses chevron")
    if (LocalUiMode.current == UiMode.Miuix) {
        BasicComponent(
            modifier = row,
            title = label,
            onClick = onClick,
            endActions = {
                MiuixIcon(
                    imageVector = MiuixIcons.Symbol.ChevronForward.toImageVector(),
                    contentDescription = null,
                    tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                    modifier = Modifier.size(18.dp).graphicsLayer { rotationZ = 90f + rotation },
                )
            },
        )
    } else {
        SegmentedListItem(
            modifier = row,
            onClick = onClick,
            colors = ListItemDefaults.segmentedColors(containerColor = Color.Transparent),
            headlineContent = { Text(label) },
            trailingContent = {
                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null,
                    modifier = Modifier.graphicsLayer { rotationZ = rotation })
            },
        )
    }
}

@Composable
private fun ReportDivider(modifier: Modifier = Modifier) {
    if (LocalUiMode.current == UiMode.Miuix) MiuixDivider(modifier)
    else HorizontalDivider(modifier)
}

private enum class ReportType { Hero, Value, Title, Body, Label }

@Composable
private fun ReportText(
    text: String,
    type: ReportType,
    modifier: Modifier = Modifier,
    muted: Boolean = false,
    color: Color = Color.Unspecified,
) {
    if (LocalUiMode.current == UiMode.Miuix) {
        val styles = MiuixTheme.textStyles
        val theme = MiuixTheme.colorScheme
        val style = when (type) {
            ReportType.Hero -> styles.title1
            ReportType.Value -> styles.title4
            ReportType.Title -> styles.headline1
            ReportType.Body -> styles.body1
            ReportType.Label -> styles.footnote1
        }
        MiuixText(text, modifier, style = style,
            color = if (color != Color.Unspecified) color else if (muted) theme.onBackgroundVariant else theme.onSurface)
    } else {
        val styles = MaterialTheme.typography
        val style = when (type) {
            ReportType.Hero -> styles.displayMedium
            ReportType.Value -> styles.titleLarge
            ReportType.Title -> styles.titleMedium
            ReportType.Body -> styles.bodyLarge
            ReportType.Label -> styles.bodySmall
        }
        val foreground = if (color != Color.Unspecified) color
            else if (muted) MaterialTheme.colorScheme.onSurfaceVariant else Color.Unspecified
        Text(text, modifier, style = style, color = foreground)
    }
}

@Composable
private fun ProgressBar(fraction: Float) {
    val animated by animateFloatAsState(fraction, label = "study progress")
    if (LocalUiMode.current == UiMode.Miuix) {
        MiuixLinearProgress(progress = { animated }, height = 5.dp)
    } else {
        LinearProgressIndicator(progress = { animated }, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun creditLabel(credits: StudyProgress.Credits): String = when {
    credits.earned != null && credits.required != null ->
        stringResource(R.string.study_progress_credit_pair, number(credits.earned), number(credits.required))
    credits.earned != null -> stringResource(R.string.study_progress_earned, number(credits.earned))
    credits.required != null -> stringResource(R.string.study_progress_required, number(credits.required))
    else -> stringResource(R.string.study_progress_missing_credits)
}

@Composable
private fun number(value: BigDecimal): String {
    val locale = ConfigurationCompat.getLocales(LocalConfiguration.current)[0] ?: Locale.ROOT
    return remember(value, locale) {
        NumberFormat.getNumberInstance(locale).apply {
            maximumFractionDigits = value.stripTrailingZeros().scale().coerceAtLeast(0)
        }.format(value)
    }
}
