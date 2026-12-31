package com.ovolife.app.data.repository

import android.content.Context
import androidx.core.content.edit
import com.ovolife.app.ui.navigation3.MainPagerGestureMode
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamiccolor.ColorSpec
import com.ovolife.app.templateApp
import com.ovolife.app.ui.UiMode
import com.ovolife.app.ui.theme.ColorMode

class SettingsRepositoryImpl : SettingsRepository {

    private val prefs by lazy {
        templateApp.getSharedPreferences("settings", Context.MODE_PRIVATE)
    }

    override var uiMode: String
        get() = prefs.getString("ui_mode", UiMode.DEFAULT_VALUE) ?: UiMode.DEFAULT_VALUE
        set(value) = prefs.edit { putString("ui_mode", value) }

    override var checkUpdate: Boolean
        get() = updateChannel != 0
        set(value) { updateChannel = if (value) 1 else 0 }

    override var updateChannel: Int
        get() = prefs.getInt("update_channel", 2)
        set(value) = prefs.edit {
            putInt("update_channel", value)
            putBoolean("check_update", value != 0)
        }

    override var checkPrerelease: Boolean
        get() = updateChannel in 2..3
        set(value) { updateChannel = if (value) 2 else 1 }

    override var themeMode: Int
        get() = ColorMode.fromValue(prefs.getInt("color_mode", 0)).value
        set(value) = prefs.edit { putInt("color_mode", ColorMode.fromValue(value).value) }

    override var miuixMonet: Boolean
        get() = prefs.getBoolean("miuix_monet", false)
        set(value) = prefs.edit { putBoolean("miuix_monet", value) }

    override var miuixPureBlack: Boolean
        get() = prefs.getBoolean("miuix_pure_black", false)
        set(value) = prefs.edit { putBoolean("miuix_pure_black", value) }

    override var keyColor: Int
        get() = prefs.getInt("key_color", 0)
        set(value) = prefs.edit { putInt("key_color", value) }

    override var colorStyle: String
        get() = prefs.getString("color_style", PaletteStyle.TonalSpot.name) ?: PaletteStyle.TonalSpot.name
        set(value) = prefs.edit { putString("color_style", value) }

    override var colorSpec: String
        get() = prefs.getString("color_spec", ColorSpec.SpecVersion.Default.name) ?: ColorSpec.SpecVersion.Default.name
        set(value) = prefs.edit { putString("color_spec", value) }

    override var enablePredictiveBack: Boolean
        get() = prefs.getBoolean("enable_predictive_back", true)
        set(value) = prefs.edit { putBoolean("enable_predictive_back", value) }

    override var enableSwipeDismiss: Boolean
        get() = prefs.getBoolean("enable_swipe_dismiss", true)
        set(value) = prefs.edit { putBoolean("enable_swipe_dismiss", value) }

    override var pagerInterceptionMode: Int
        get() = MainPagerGestureMode.fromStored(
            prefs.getInt("pager_interception_mode", MainPagerGestureMode.CrossAxis.storedValue),
        ).storedValue
        set(value) = prefs.edit {
            putInt("pager_interception_mode", MainPagerGestureMode.fromStored(value).storedValue)
        }

    override var enableBlur: Boolean
        get() = prefs.getBoolean("enable_blur", true)
        set(value) = prefs.edit { putBoolean("enable_blur", value) }

    override var enableFloatingBottomBar: Boolean
        get() = prefs.getBoolean("enable_floating_bottom_bar", false)
        set(value) = prefs.edit { putBoolean("enable_floating_bottom_bar", value) }

    override var enableFloatingBottomBarBlur: Boolean
        get() = prefs.getBoolean("enable_floating_bottom_bar_blur", true)
        set(value) = prefs.edit { putBoolean("enable_floating_bottom_bar_blur", value) }

    override var navigationRailExpanded: Boolean
        get() = prefs.getBoolean("navigation_rail_expanded", false)
        set(value) = prefs.edit { putBoolean("navigation_rail_expanded", value) }

    override var pageScale: Float
        get() = prefs.getFloat("page_scale", 1.0f)
        set(value) = prefs.edit { putFloat("page_scale", value) }
}



