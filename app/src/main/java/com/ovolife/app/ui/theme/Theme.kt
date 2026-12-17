package com.ovolife.app.ui.theme

import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamiccolor.ColorSpec
import com.ovolife.app.ui.LocalUiMode
import com.ovolife.app.ui.UiMode

enum class ColorMode(val value: Int) {
    SYSTEM(0),
    LIGHT(1),
    DARK(2),
    MONET_SYSTEM(3),
    MONET_LIGHT(4),
    MONET_DARK(5);

    companion object {
        private const val LEGACY_AMOLED_VALUE = 6

        fun fromValue(value: Int) = entries.find { it.value == value }
            ?: if (value == LEGACY_AMOLED_VALUE) DARK else SYSTEM
    }

    val isSystem: Boolean get() = value == 0 || value == 3
    val isDark: Boolean get() = value == 2 || value == 5
    val isMonet: Boolean get() = value in 3..5

    fun toNonMonetMode(): Int = when (this) {
        MONET_SYSTEM -> 0
        MONET_LIGHT -> 1
        MONET_DARK -> 2
        else -> value
    }

    fun toMonetMode(): Int = when (this) {
        SYSTEM -> 3
        LIGHT -> 4
        DARK -> 5
        else -> value
    }
}

internal fun ColorMode.usesDarkColors(systemDark: Boolean): Boolean =
    isDark || (isSystem && systemDark)

internal fun themeModeForFollowSystem(followSystem: Boolean, darkColors: Boolean): ColorMode =
    if (followSystem) ColorMode.SYSTEM else if (darkColors) ColorMode.DARK else ColorMode.LIGHT

// Miuix rc06 handles CMF and selects the 2026 spec internally. Keep the Material
// picker and fallback behavior unchanged when switching from a Miuix CMF palette.
internal val miuixPaletteStyles: List<PaletteStyle> = PaletteStyle.KnownStyles
internal val supportedPaletteStyles = miuixPaletteStyles.filterNot { it is PaletteStyle.Cmf }

internal fun paletteStyleOrDefault(name: String?, allowCmf: Boolean = false): PaletteStyle =
    (if (allowCmf) miuixPaletteStyles else supportedPaletteStyles).firstOrNull { it.name == name }
        ?: PaletteStyle.TonalSpot

data class AppSettings(
    val colorMode: ColorMode,
    val keyColor: Int,
    val paletteStyle: PaletteStyle,
    val colorSpec: ColorSpec.SpecVersion,
    val miuixPureBlack: Boolean = false,
)

object ThemeController {
    fun getAppSettings(context: Context): AppSettings {
        val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
        val uiMode = prefs.getString("ui_mode", UiMode.DEFAULT_VALUE) ?: UiMode.DEFAULT_VALUE
        var colorModeValue = ColorMode.fromValue(
            prefs.getInt("color_mode", ColorMode.SYSTEM.value),
        ).value

        if (uiMode == "miuix") {
            val miuixMonet = prefs.getBoolean("miuix_monet", false)
            val colorMode = ColorMode.fromValue(colorModeValue)
            colorModeValue = if (!miuixMonet && colorMode.isMonet) {
                colorMode.toNonMonetMode()
            } else if (miuixMonet && !colorMode.isMonet) {
                colorMode.toMonetMode()
            } else {
                colorModeValue
            }
        }

        val colorMode = ColorMode.fromValue(colorModeValue)
        val keyColor = prefs.getInt("key_color", 0)
        val paletteStyle = paletteStyleOrDefault(
            prefs.getString("color_style", null),
            allowCmf = uiMode == "miuix",
        )
        val colorSpecStr = prefs.getString("color_spec", ColorSpec.SpecVersion.Default.name)
        val colorSpec = try {
            ColorSpec.SpecVersion.valueOf(colorSpecStr!!)
        } catch (_: Exception) {
            ColorSpec.SpecVersion.Default
        }

        return AppSettings(
            colorMode = colorMode,
            keyColor = keyColor,
            paletteStyle = paletteStyle,
            colorSpec = colorSpec,
            miuixPureBlack = prefs.getBoolean("miuix_pure_black", false),
        )
    }
}

@Composable
fun TemplateTheme(
    appSettings: AppSettings? = null,
    uiMode: UiMode = LocalUiMode.current,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val currentAppSettings = appSettings ?: ThemeController.getAppSettings(context)

    when (uiMode) {
        UiMode.Miuix -> MiuixTemplateTheme(
            appSettings = currentAppSettings,
            content = content
        )

        UiMode.Material -> MaterialTemplateTheme(
            appSettings = currentAppSettings,
            content = content
        )
    }
}

@Composable
@ReadOnlyComposable
fun isInDarkTheme(): Boolean {
    return when (LocalColorMode.current) {
        1, 4 -> false  // Force light mode
        2, 5 -> true   // Force dark mode
        else -> isSystemInDarkTheme()  // Follow system (0 or default)
    }
}


val LocalColorMode = staticCompositionLocalOf { 0 }

val LocalEnableBlur = staticCompositionLocalOf { false }

val LocalEnableFloatingBottomBar = staticCompositionLocalOf { false }

val LocalEnableFloatingBottomBarBlur = staticCompositionLocalOf { false }
