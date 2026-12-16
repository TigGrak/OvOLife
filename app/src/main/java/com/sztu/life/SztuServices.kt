package com.sztu.life

import android.content.Context
import com.sztu.life.account.AccountKind
import com.sztu.life.account.SecureAccountStore
import com.sztu.life.campuscard.CampusCardController
import com.sztu.life.net.WebCookieCleaner
import com.sztu.life.session.SecureSessionStore
import com.sztu.life.session.SessionKind
import com.sztu.life.timetable.data.FeaturePreferencesStore
import com.sztu.life.timetable.data.TimetableStore
import com.sztu.life.timetable.remote.TimetableImporter
import kotlinx.coroutines.CoroutineScope

/** Application-scoped feature services. Appearance settings live in the UI Kit's repository. */
class SztuServices(
    context: Context,
    scope: CoroutineScope,
) {
    val timetableStore = TimetableStore(context)
    val featurePreferences = FeaturePreferencesStore(context)
    val accounts = SecureAccountStore(context)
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

    /** Clear timetable data and all scheduled/loaded auth state so the next sync cannot resurrect it. */
    fun clearTimetableData() {
        sessions.clear(SessionKind.TIMETABLE)
        timetableStore.clear()
        pendingTimetableChanges.value = null
        accounts.clear(AccountKind.TIMETABLE)
        WebCookieCleaner.clear(SessionKind.TIMETABLE)
    }
}
