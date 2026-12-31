package com.ovolife.app.ui.screen.about

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.ovolife.app.R
import com.ovolife.app.ui.LocalUiMode
import com.ovolife.app.ui.UiMode
import com.ovolife.app.ui.component.dialog.LocalDialogTransitions
import com.ovolife.app.ui.component.material.SegmentedListItem
import com.sztu.life.ui.AppDialog
import com.sztu.life.ui.AppDialogActions
import java.time.LocalDate
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.basic.BasicComponentDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Starred
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme

private const val INACTIVE_DAYS = 3L
private const val REMIND_LATER_DAYS = 7L

internal data class StarUsage(val lastDay: Long = -1, val nextDay: Long = 0, val pending: Boolean = false) {
    fun visit(today: Long): StarUsage {
        val returnedAfterGap = lastDay >= 0 && today - lastDay > INACTIVE_DAYS && today >= nextDay
        return copy(lastDay = today, pending = pending || returnedAfterGap)
    }

    fun due(today: Long) = pending && today >= nextDay
    fun snooze(today: Long) = copy(nextDay = today + REMIND_LATER_DAYS, pending = false)
}

private fun Context.starPrefs() = getSharedPreferences("star_prompt", Context.MODE_PRIVATE)

internal fun stopStarPrompts(context: Context) {
    context.starPrefs().edit().clear().putBoolean("disabled", true).apply()
}

@Composable
internal fun StarPromptHost(eligible: Boolean, checkingUpdate: () -> Boolean) {
    val context = LocalContext.current.applicationContext
    val prefs = remember(context) { context.starPrefs() }
    val transitions = LocalDialogTransitions.current
    val view = LocalView.current
    val handler = LocalUriHandler.current
    var resumed by remember { mutableStateOf(false) }
    var show by rememberSaveable { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        if (!prefs.getBoolean("disabled", false)) {
            val today = LocalDate.now().toEpochDay()
            val previous = StarUsage(
                lastDay = prefs.getLong("last", -1),
                nextDay = prefs.getLong("next", 0),
                pending = prefs.getBoolean("pending", false),
            )
            val usage = previous.visit(today)
            if (previous != usage) {
                prefs.edit().remove("days").putLong("last", usage.lastDay).putBoolean("pending", usage.pending).apply()
            }
        }
        resumed = true
        onPauseOrDispose { resumed = false }
    }
    LaunchedEffect(resumed, eligible) {
        if (!eligible) show = false
        if (!resumed || show || !eligible || prefs.getBoolean("disabled", false)) return@LaunchedEffect
        val today = LocalDate.now().toEpochDay()
        val usage = StarUsage(
            nextDay = prefs.getLong("next", 0),
            pending = prefs.getBoolean("pending", false),
        )
        if (!usage.due(today)) return@LaunchedEffect
        delay(3000)
        if (!view.hasWindowFocus() || !transitions?.cards.isNullOrEmpty() || checkingUpdate() ||
            prefs.getBoolean("disabled", false)) return@LaunchedEffect
        // Reserve the cooldown before showing so process death cannot immediately repeat it.
        val snoozed = usage.snooze(today)
        prefs.edit().putLong("next", snoozed.nextDay).putBoolean("pending", snoozed.pending).apply()
        show = true
    }
    StarPromptDialog(show && eligible, onDismiss = { never ->
        if (never) stopStarPrompts(context)
        show = false
    }, onStar = {
        handler.openUri(REPOSITORY)
        stopStarPrompts(context)
        show = false
    })
}

@Composable
internal fun StarPromptDialog(show: Boolean, onDismiss: (Boolean) -> Unit, onStar: () -> Unit) {
    AppDialog(
        show = show,
        title = stringResource(R.string.star_prompt_title),
        summary = stringResource(R.string.star_prompt_message),
        onDismissRequest = { onDismiss(false) },
    ) {
        val label = stringResource(R.string.star_prompt_open)
        if (LocalUiMode.current == UiMode.Miuix) {
            val colors = MiuixTheme.colorScheme
            Card(
                modifier = Modifier.padding(top = 8.dp),
                colors = CardDefaults.defaultColors(colors.surfaceContainer, Color.Transparent),
            ) {
                ArrowPreference(
                    title = label,
                    modifier = Modifier.starBackground(colors.primary),
                    titleColor = BasicComponentDefaults.titleColor(colors.primary),
                    startAction = {
                        top.yukonga.miuix.kmp.basic.Icon(
                            MiuixIcons.Symbol.Starred.toImageVector(), null, Modifier.size(24.dp),
                            tint = colors.primary,
                        )
                    },
                    onClick = onStar,
                )
            }
        } else {
            val colors = MaterialTheme.colorScheme
            SegmentedListItem(
                modifier = Modifier.padding(top = 8.dp).clip(MaterialTheme.shapes.large)
                    .background(colors.surfaceBright).starBackground(colors.primary),
                colors = ListItemDefaults.segmentedColors(containerColor = Color.Transparent),
                onClick = onStar,
                leadingContent = { androidx.compose.material3.Icon(Icons.Filled.Star, null, tint = colors.primary) },
                headlineContent = { androidx.compose.material3.Text(label, color = colors.primary) },
            )
        }
        AppDialogActions(
            confirmText = stringResource(R.string.star_prompt_never),
            onConfirm = { onDismiss(true) },
            dismissText = stringResource(R.string.dialog_later),
            onDismiss = { onDismiss(false) },
        )
    }
}
