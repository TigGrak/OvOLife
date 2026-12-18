package com.sztu.life

import android.content.Context
import com.sztu.life.account.AccountKind
import com.sztu.life.account.SecureAccountStore
import com.sztu.life.account.TimetableCredential
import com.sztu.life.account.TimetableCredentialSave
import com.sztu.life.account.TimetableCredentialStore
import com.sztu.life.campuscard.CampusCardController
import com.sztu.life.net.WebCookieCleaner
import com.sztu.life.session.SecureSessionStore
import com.sztu.life.session.SessionKind
import com.sztu.life.timetable.data.FeaturePreferencesStore
import com.sztu.life.timetable.data.PersonalScheduleStore
import com.sztu.life.timetable.data.TimetableStore
import com.sztu.life.timetable.remote.TimetableImporter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Application-scoped feature services. Appearance settings live in the UI Kit's repository. */
class SztuServices(
    context: Context,
    private val scope: CoroutineScope,
) {
    private val appContext = context.applicationContext
    val timetableStore = TimetableStore(context)
    val personalScheduleStore by lazy { PersonalScheduleStore(context) }
    val featurePreferences = FeaturePreferencesStore(context)
    val accounts = SecureAccountStore(context)
    internal val timetableCredential = TimetableCredentialStore(context)
    private val timetableRefreshState =
        context.applicationContext.getSharedPreferences("timetable_refresh_state", Context.MODE_PRIVATE)
    private val _timetableLoginRequired = MutableStateFlow(timetableRefreshState.getBoolean("login_required", false))
    internal val timetableLoginRequired = _timetableLoginRequired.asStateFlow()
    val sessions = SecureSessionStore(context)
    val timetableImporter = TimetableImporter(timetableStore, featurePreferences, sessions)
    val campusCard = CampusCardController(accounts, sessions, scope)
    val campusLoginTrigger = kotlinx.coroutines.flow.MutableStateFlow(0)
    val timetableLoginTrigger = kotlinx.coroutines.flow.MutableStateFlow(0)
    val updateCheckTrigger = kotlinx.coroutines.flow.MutableStateFlow(0)
    val pendingUpdate = kotlinx.coroutines.flow.MutableStateFlow<com.ovolife.app.ui.util.LatestVersionInfo?>(null)
    val pendingTimetableChanges = kotlinx.coroutines.flow.MutableStateFlow<com.sztu.life.timetable.data.TimetableChanges?>(null)
    val updateCheckMutex = kotlinx.coroutines.sync.Mutex()
    var campusStartupRefreshDone = false
    var updateCheckDone = false
    var timetableAutoCentered = false

    internal fun setTimetableLoginRequired(required: Boolean) {
        if (_timetableLoginRequired.value == required) return
        _timetableLoginRequired.value = required
        timetableRefreshState.edit().putBoolean("login_required", required).apply()
    }

    internal fun saveTimetableCredential(
        credential: TimetableCredential,
        revision: Long,
        onFailure: () -> Unit,
    ) {
        scope.launch(Dispatchers.IO) {
            if (timetableCredential.saveIfCurrent(credential, revision) == TimetableCredentialSave.Failed) {
                withContext(Dispatchers.Main) { onFailure() }
            }
        }
    }

    /** The store reconciles reminders on commit. Refresh the widget from that same file. */
    internal fun refreshPersonalScheduleSurfaces() {
        scope.launch(Dispatchers.IO) {
            runCatching { com.sztu.life.widget.TodayTimetableWidgetProvider.refreshAll(appContext) }
        }
    }

    /** Clear imported timetable and auth; personal schedule entries are stored separately. */
    fun clearTimetableData() {
        sessions.clear(SessionKind.TIMETABLE)
        timetableStore.clear()
        pendingTimetableChanges.value = null
        accounts.clear(AccountKind.TIMETABLE)
        timetableCredential.clear()
        setTimetableLoginRequired(false)
        WebCookieCleaner.clear(SessionKind.TIMETABLE)
    }
}
