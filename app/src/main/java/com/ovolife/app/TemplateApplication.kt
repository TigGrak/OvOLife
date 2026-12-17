package com.ovolife.app

import android.app.Application
import android.content.SharedPreferences
import android.content.res.Configuration
import android.content.pm.ApplicationInfo
import android.os.Build
import android.os.UserManager
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import com.sztu.life.SztuServices
import com.sztu.life.widget.TodayTimetableWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.Cache
import okhttp3.OkHttpClient
import org.lsposed.hiddenapibypass.HiddenApiBypass
import java.io.File
import java.util.Locale

lateinit var templateApp: TemplateApplication

class TemplateApplication : Application(), ViewModelStoreOwner {

    lateinit var services: SztuServices
        private set

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    companion object {
        fun setEnableOnBackInvokedCallback(appInfo: ApplicationInfo, enable: Boolean) {
            runCatching {
                val applicationInfoClass = ApplicationInfo::class.java
                val method = applicationInfoClass.getDeclaredMethod("setEnableOnBackInvokedCallback", Boolean::class.javaPrimitiveType)
                method.isAccessible = true
                method.invoke(appInfo, enable)
            }
        }
    }

    lateinit var okhttpClient: OkHttpClient
    private val appViewModelStore by lazy { ViewModelStore() }

    private fun applyFirstRunDefaults() {
        val meta = getSharedPreferences("sztu_meta", MODE_PRIVATE)
        if (meta.getBoolean("first_run_defaults", false)) return
        val settings = com.ovolife.app.data.repository.SettingsRepositoryImpl()
        settings.uiMode = "miuix"
        settings.miuixMonet = false
        settings.enableBlur = true
        settings.enablePredictiveBack = true
        settings.enableFloatingBottomBar = false
        settings.enableFloatingBottomBarBlur = false
        settings.updateChannel = 2
        meta.edit().putBoolean("first_run_defaults", true).apply()
    }

    private fun clearStaleWorkOnce() {
        val prefs = getSharedPreferences("sztu_meta", MODE_PRIVATE)
        if (prefs.getBoolean("stale_work_cleared", false)) return
        androidx.work.WorkManager.getInstance(this).cancelAllWork()
        prefs.edit().putBoolean("stale_work_cleared", true).apply()
    }

    private fun isUserUnlocked(): Boolean =
        getSystemService(UserManager::class.java)?.isUserUnlocked == true

    private var widgetNight = 0
    private val widgetSettings = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == null || key == "color_mode" || key == "key_color" ||
            key == "semester_start" || key == "show_weekends"
        ) TodayTimetableWidgetProvider.refreshAll(this)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val night = newConfig.uiMode and Configuration.UI_MODE_NIGHT_MASK
        if (night != widgetNight) {
            widgetNight = night
            TodayTimetableWidgetProvider.refreshAll(this)
        }
    }

    override fun onCreate() {
        super.onCreate()
        templateApp = this

        // The app is no longer directBootAware: all components start after the user is unlocked,
        // so services must always be initialized here.
        services = SztuServices(this, applicationScope)
        com.sztu.life.notification.ClassReminderNotifier.ensureChannel(this)
        applyFirstRunDefaults()
        clearStaleWorkOnce()
        widgetNight = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        for (name in listOf("settings", "sztu_feature_prefs")) {
            getSharedPreferences(name, MODE_PRIVATE).registerOnSharedPreferenceChangeListener(widgetSettings)
        }
        com.sztu.life.notification.ReminderScheduler.reschedule(this)
        com.sztu.life.sync.TimetableSyncScheduler.reschedule(
            this,
            services.featurePreferences.values.value.autoRefreshDays,
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val prefs = this.getSharedPreferences("settings", MODE_PRIVATE)
            val enable = prefs.getBoolean("enable_predictive_back", true)
            HiddenApiBypass.addHiddenApiExemptions("Landroid/content/pm/ApplicationInfo;->setEnableOnBackInvokedCallback")
            setEnableOnBackInvokedCallback(applicationInfo, enable)
        }

        okhttpClient =
            OkHttpClient.Builder().cache(Cache(File(cacheDir, "okhttp"), 10 * 1024 * 1024))
                .addInterceptor { block ->
                    block.proceed(
                        block.request().newBuilder()
                            .header("User-Agent", "OvOLife/${BuildConfig.VERSION_CODE}")
                            .header("Accept-Language", Locale.getDefault().toLanguageTag()).build()
                    )
                }.build()
    }

    override val viewModelStore: ViewModelStore
        get() = appViewModelStore
}





