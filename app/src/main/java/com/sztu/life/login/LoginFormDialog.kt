package com.sztu.life.login

import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.CardDefaults as MiuixCardDefaults
import com.ovolife.app.ui.LocalUiMode
import com.ovolife.app.ui.UiMode
import top.yukonga.miuix.kmp.preference.ArrowPreference
import android.animation.ValueAnimator
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.slideOutVertically
import com.sztu.life.timetable.ui.ConflictNotice
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.sztu.life.ui.PageSpinner
import com.sztu.life.ui.PageText
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import com.ovolife.app.R
import com.sztu.life.session.SessionKind
import com.sztu.life.ui.AppDialog
import com.sztu.life.ui.AppDialogActions
import com.sztu.life.ui.AppTextField
import com.sztu.life.ui.rememberPageColors

internal data class LoginFormUiState(
    val loading: Boolean = true,
    val pageReady: Boolean = false,
    val captchaRequired: Boolean = false,
    val captchaDataUrl: String? = null,
    val rememberedForm: Boolean = false,
    val submitting: Boolean = false,
    val error: String? = null,
)

private val FormSpacing = 4.dp
private const val TIMETABLE_LOADER_FADE_END = 0.38f

/** The native login UI has no dependency on the session or WebView; it renders the current state. */
@Composable
internal fun LoginFormDialog(
    kind: SessionKind,
    show: Boolean,
    state: LoginFormUiState,
    captchaImage: ImageBitmap?,
    username: String,
    onUsernameChange: (String) -> Unit,
    password: String,
    onPasswordChange: (String) -> Unit,
    captcha: String,
    onCaptchaChange: (String) -> Unit,
    onDismissRequest: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onSubmit: () -> Unit,
    onManual: () -> Unit,
    onDismissFinished: () -> Unit = {},
) {
    val canSubmit = state.pageReady && !state.submitting && username.isNotBlank() &&
        password.isNotBlank() && (!state.captchaRequired || captcha.isNotBlank())
    val retry = !state.loading && !state.pageReady
    val reflow = if (kind == SessionKind.TIMETABLE) rememberTimetableReflow(state.loading) else null

    AppDialog(
        show = show,
        title = stringResource(
            if (kind == SessionKind.CAMPUS_CARD) R.string.login_form_title_campus
            else R.string.login_form_title_timetable,
        ),
        onDismissRequest = onDismissRequest,
        onDismissFinished = onDismissFinished,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(FormSpacing),
        ) {
            AppTextField(username, onUsernameChange, stringResource(R.string.login_form_username),
                enabled = !state.submitting)
            AppTextField(password, onPasswordChange, stringResource(R.string.login_form_password),
                password = true, enabled = !state.submitting)
            LoginVerificationSection(
                reflow = reflow,
                state = state,
                captchaImage = captchaImage,
                captcha = captcha,
                onCaptchaChange = onCaptchaChange,
                onManual = onManual,
            )
            AppDialogActions(
                confirmText = stringResource(if (retry) R.string.login_form_retry else R.string.login_form_submit),
                confirmEnabled = retry || canSubmit,
                onConfirm = if (retry) onRetry else onSubmit,
                onDismiss = onCancel,
            )
        }
    }
}

private class TimetableReflow(val progress: State<Float>) {
    var lastReadyHeight: Int? = null
}

@Composable
private fun rememberTimetableReflow(loading: Boolean): TimetableReflow {
    val animate = remember(loading) { ValueAnimator.areAnimatorsEnabled() }
    val target = if (loading) 0f else 1f
    val phase = if (animate) {
        animateFloatAsState(target, tween(280, easing = FastOutSlowInEasing), label = "Timetable login reflow")
    } else {
        rememberUpdatedState(target)
    }
    return remember(phase) { TimetableReflow(phase) }
}

private fun interpolateHeight(from: Int, to: Int, progress: Float): Int =
    (from + (to - from) * progress).roundToInt()

@Composable
private fun LoginVerificationSection(
    reflow: TimetableReflow?,
    state: LoginFormUiState,
    captchaImage: ImageBitmap?,
    captcha: String,
    onCaptchaChange: (String) -> Unit,
    onManual: () -> Unit,
) {
    val colors = rememberPageColors()
    val image = captchaImage?.takeIf { state.captchaRequired }
    val animate = remember(state.loading, image != null) { ValueAnimator.areAnimatorsEnabled() }
    // Give the loader time to fade before the web entry moves into its old position.
    val linkProgress = animateFloatAsState(
        targetValue = if (image == null) 0f else 1f,
        animationSpec = tween(
            durationMillis = if (animate) 200 else 0,
            delayMillis = if (animate && image != null && reflow == null) 100 else 0,
            easing = LinearOutSlowInEasing,
        ),
        label = "Login web entry position",
    )
    Layout(
        modifier = Modifier.fillMaxWidth().clipToBounds(),
        content = {
            // Match the vertical padding inside AppTextField as well as the parent row gap.
            Box(Modifier.fillMaxWidth().padding(vertical = FormSpacing)) {
                if (LocalUiMode.current == UiMode.Miuix) {
                    MiuixCard(
                        modifier = Modifier.fillMaxWidth(),
                        colors = MiuixCardDefaults.defaultColors(color = colors.surfaceHigh),
                    ) {
                        ArrowPreference(
                            title = stringResource(R.string.login_form_manual_login),
                            enabled = !state.submitting,
                            onClick = onManual,
                        )
                    }
                } else TextButton(onClick = onManual, enabled = !state.submitting, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.login_form_manual_login), color = colors.primary)
                }
            }
            // Reveal only the space already vacated by the link, even on transparent surfaces.
            val challengeBounds = if (image != null) Modifier.drawWithContent {
                clipRect(bottom = size.height * linkProgress.value) { this@drawWithContent.drawContent() }
            } else Modifier.excludedFromAccessibility()
            Box(challengeBounds) {
                if (image != null) {
                    // The field and image also leave composition together when this challenge is
                    // invalidated. Never keep the old image/IME state around to animate an exit.
                    LoginCaptchaRow(
                        value = captcha,
                        onValueChange = onCaptchaChange,
                        image = image,
                        enabled = !state.submitting,
                        modifier = when {
                            !animate -> Modifier
                            reflow == null -> Modifier.challengeEntrance()
                            else -> Modifier.challengeReveal(reflow.progress)
                        },
                    )
                } else {
                    // Measure with the theme's real field/font metrics, but never place this
                    // placeholder. It cannot be focused, drawn, or exposed to accessibility.
                    LoginCaptchaRow(value = "", onValueChange = {}, image = null, enabled = false)
                }
            }
            Box {
                if (reflow != null) {
                    val visible = remember(reflow) {
                        derivedStateOf { reflow.progress.value < TIMETABLE_LOADER_FADE_END }
                    }.value
                    if (visible) {
                        LoginLoadingHint(
                            loading = state.loading,
                            indicator = true,
                            modifier = Modifier.graphicsLayer {
                                alpha = (1f - reflow.progress.value / TIMETABLE_LOADER_FADE_END)
                                    .coerceIn(0f, 1f)
                            },
                        )
                    }
                } else if (animate) {
                    AnimatedVisibility(
                        visible = state.loading,
                        enter = fadeIn(tween(140, delayMillis = 100)),
                        exit = fadeOut(tween(140)) +
                            slideOutVertically(tween(140)) { it / 3 },
                    ) { LoginLoadingHint(state.loading, indicator = true) }
                } else if (state.loading) {
                    LoginLoadingHint(loading = true, indicator = true)
                }
            }
            Box {
                state.error?.let { message ->
                    Box(Modifier.fillMaxWidth().padding(vertical = FormSpacing).noticeEntrance(animate)) {
                        ConflictNotice(message, inset = false, miuixContainer = colors.surfaceHigh)
                    }
                }
            }
            Box(Modifier.excludedFromAccessibility()) {
                if (reflow != null) LoginLoadingHint(loading = false, indicator = false)
            }
        },
    ) { measurables, constraints ->
        val loose = constraints.copy(minHeight = 0)
        val manual = measurables[0].measure(loose)
        val challenge = measurables[1].measure(loose)
        val loader = measurables[2].measure(loose)
        val error = measurables[3].measure(loose)
        val gap = FormSpacing.roundToPx()
        val controlsEnd = if (image != null) challenge.height else 0
        val errorTop = if (controlsEnd == 0) 0 else controlsEnd + gap
        val readyHeight = if (error.height > 0) errorTop + error.height else controlsEnd

        val height = if (reflow == null) {
            // Reserve the challenge height so loading does not move the credential fields.
            constraints.constrainHeight(maxOf(challenge.height, loader.height, readyHeight))
        } else {
            val compact = measurables[4].measure(loose).height
            val full = maxOf(challenge.height, compact)
            if (!state.loading) reflow.lastReadyHeight = readyHeight
            val expanded = reflow.lastReadyHeight ?: full
            val progress = reflow.progress.value
            // Open the verification area slightly ahead of the sliding control so
            // the image and field have room to travel without being squeezed.
            val sizeProgress = progress * (2f - progress)
            val visibleHeight = interpolateHeight(compact, expanded, sizeProgress)
            constraints.constrainHeight(visibleHeight)
        }
        // Keep the challenge in the credential group. Only the page status belongs below the link.
        val linkTop = if (animate) {
            ((challenge.height + gap) * linkProgress.value).roundToInt()
        } else if (image != null) challenge.height + gap else 0
        val statusTop = linkTop + manual.height + gap
        layout(constraints.maxWidth, constraints.constrainHeight(height + manual.height + gap)) {
            if (image != null) challenge.placeRelative(0, 0)
            manual.placeRelative(0, linkTop)
            if (error.height > 0) error.placeRelative(0, statusTop)
            if (loader.height > 0) {
                val center = if (reflow == null) (height - loader.height).coerceAtLeast(0) / 2 else 0
                loader.placeRelative(0, manual.height + gap + center)
            }
        }
    }
}

@Composable
private fun LoginLoadingHint(
    loading: Boolean,
    indicator: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = rememberPageColors()
    Row(
        modifier = if (loading) modifier else modifier.excludedFromAccessibility(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val iconSize = Modifier.size(18.dp)
        if (indicator) {
            PageSpinner(18.dp)
        } else {
            Spacer(iconSize)
        }
        PageText(
            stringResource(R.string.login_form_loading),
            Modifier.padding(start = 8.dp),
            color = colors.onBackground,
        )
    }
}

// Components measured only for size must not leak disabled inputs or autofill
// targets into the platform's merged accessibility tree.
private fun Modifier.excludedFromAccessibility() = clearAndSetSemantics { hideFromAccessibility() }

@Composable
private fun Modifier.noticeEntrance(animate: Boolean): Modifier {
    if (!animate) return this
    val transition = rememberTransition(
        remember { MutableTransitionState(false).apply { targetState = true } },
        label = "Login notice",
    )
    val progress = transition.animateFloat(
        transitionSpec = { tween(160, delayMillis = 120) }, label = "Notice fade",
    ) { if (it) 1f else 0f }
    return graphicsLayer {
        alpha = progress.value
        translationY = 6.dp.toPx() * (1f - progress.value)
    }
}

@Composable
private fun Modifier.challengeEntrance(): Modifier {
    val transition = rememberTransition(
        remember { MutableTransitionState(false).apply { targetState = true } },
        label = "Login challenge entrance",
    )
    val entrance = transition.animateFloat(
        transitionSpec = { tween(200, delayMillis = 140, easing = LinearOutSlowInEasing) },
        label = "Challenge reveal",
    ) { ready -> if (ready) 1f else 0f }
    return challengeReveal(entrance)
}

private fun Modifier.challengeReveal(entrance: State<Float>) = graphicsLayer {
    val progress = entrance.value
    translationY = 36.dp.toPx() * (1f - progress)
    alpha = progress
}

@Composable
private fun LoginCaptchaRow(
    value: String,
    onValueChange: (String) -> Unit,
    image: ImageBitmap?,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        AppTextField(
            value, onValueChange, stringResource(R.string.login_form_captcha),
            enabled = enabled, modifier = Modifier.weight(1f),
        )
        val imageSize = Modifier.padding(start = 8.dp).size(110.dp, 52.dp)
        if (image == null) {
            Spacer(imageSize)
        } else {
            Image(
                image, stringResource(R.string.login_form_captcha_image),
                modifier = imageSize, contentScale = ContentScale.Fit,
            )
        }
    }
}
