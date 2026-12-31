package com.ovolife.app

import android.app.Application
import android.content.SharedPreferences
import android.content.res.Configuration
import android.content.pm.ApplicationInfo
import android.os.Build
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import com.sztu.life.SztuServices
import com.sztu.life.widget.requestTimetableWidgetRefresh
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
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

    private var widgetNight = 0
    private val widgetSettings = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == null || key == "color_mode" || key == "key_color" ||
            key == "semester_start" || key == "manual_semester_start" ||
            key == "calendar_semester_id" || key == "calendar_semester_start" || key == "show_weekends"
        ) requestTimetableWidgetRefresh(this)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val night = newConfig.uiMode and Configuration.UI_MODE_NIGHT_MASK
        if (night != widgetNight) {
            widgetNight = night
            requestTimetableWidgetRefresh(this)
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
        widgetNight = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        for (name in listOf("settings", "sztu_feature_prefs")) {
            getSharedPreferences(name, MODE_PRIVATE).registerOnSharedPreferenceChangeListener(widgetSettings)
        }
        com.sztu.life.sync.TimetableSyncScheduler.reschedule(
            this,
            if (services.consent.state.value.accepted) services.featurePreferences.values.value.autoRefreshDays else 0,
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val prefs = this.getSharedPreferences("settings", MODE_PRIVATE)
            val enable = prefs.getBoolean("enable_predictive_back", true)
            HiddenApiBypass.addHiddenApiExemptions("Landroid/content/pm/ApplicationInfo;->setEnableOnBackInvokedCallback")
            setEnableOnBackInvokedCallback(applicationInfo, enable)
        }

        applicationScope.launch(Dispatchers.IO) {
            // Leave verified APKs available to the installer, and recent reports to share targets.
            val cutoff = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
            runCatching {
                val apk = com.ovolife.app.ui.util.UpdateDownloader.file(this@TemplateApplication)
                val partial = File(apk.parentFile, apk.name + ".part")
                if (partial.isFile && partial.lastModified() < cutoff) partial.delete()
                File(cacheDir, "logs").listFiles()?.forEach {
                    if (it.isFile && it.name.startsWith("OvOLife_bugreport_") &&
                        it.name.endsWith(".txt.gz") && it.lastModified() < cutoff
                    ) it.delete()
                }
            }
        }
        okhttpClient =
            OkHttpClient.Builder().cache(Cache(File(cacheDir, "okhttp"), 2 * 1024 * 1024))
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





