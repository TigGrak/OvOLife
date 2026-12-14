package com.ovolife.app.ui.screen.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.ovolife.app.ui.util.BatteryOptimization

data class BatteryOptimizationUiState(
    val ignoring: Boolean,
    val request: () -> Unit,
)

@Composable
fun rememberBatteryOptimizationState(): BatteryOptimizationUiState {
    val context = LocalContext.current
    var ignoring by remember { mutableStateOf(BatteryOptimization.isIgnoring(context)) }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        ignoring = BatteryOptimization.isIgnoring(context)
    }
    LifecycleResumeEffect(Unit) {
        ignoring = BatteryOptimization.isIgnoring(context)
        onPauseOrDispose { }
    }
    return BatteryOptimizationUiState(ignoring) {
        runCatching {
            launcher.launch(BatteryOptimization.requestIntent(context))
        }.onFailure {
            runCatching { context.startActivity(BatteryOptimization.settingsIntent()) }
        }
    }
}
