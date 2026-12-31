package com.sztu.life

import android.content.Context
import android.widget.Toast
import com.ovolife.app.R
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
import com.sztu.life.timetable.remote.TimetableRefreshResult
import com.sztu.life.net.SessionExpiredException
import com.sztu.life.widget.requestTimetableWidgetRefresh
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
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
    internal val consent = Consent(appContext)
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
    val timetableImporter = TimetableImporter(timetableStore, featurePreferences, sessions, allowed = { consent.state.value.accepted })
    val campusCard = CampusCardController(accounts, sessions, scope) { consent.allows(SessionKind.CAMPUS_CARD) }
    internal val wallet = com.sztu.life.campuscard.WalletLedger(sessions, scope, campusCard)
    val campusLoginTrigger = kotlinx.coroutines.flow.MutableStateFlow(0)
    val timetableRefreshTrigger = kotlinx.coroutines.flow.MutableStateFlow(false)
    val timetableLoginTrigger = kotlinx.coroutines.flow.MutableStateFlow(0)
    val updateCheckTrigger = kotlinx.coroutines.flow.MutableStateFlow(0)
    val pendingUpdate = kotlinx.coroutines.flow.MutableStateFlow<com.ovolife.app.ui.util.LatestVersionInfo?>(null)
    val pendingTimetableChanges = kotlinx.coroutines.flow.MutableStateFlow<com.sztu.life.timetable.data.TimetableChanges?>(null)
    val updateCheckMutex = kotlinx.coroutines.sync.Mutex()
    var campusStartupRefreshDone = false
    var updateCheckDone = false
    var timetableAutoCentered = false

    internal fun answerConsent(agree: Boolean) {
        val before = consent.state.value
        consent.answer(agree)
        if (!before.accepted && consent.state.value.accepted) {
            com.sztu.life.sync.TimetableSyncScheduler.reschedule(appContext, featurePreferences.values.value.autoRefreshDays)
        }
    }

    internal fun withdrawConsent() {
        consent.withdraw()
        com.sztu.life.sync.TimetableSyncScheduler.reschedule(appContext, 0)
        campusCard.logout()
        sessions.clear(SessionKind.TIMETABLE)
        accounts.clear(AccountKind.TIMETABLE)
        timetableCredential.clear()
        WebCookieCleaner.clear(SessionKind.TIMETABLE)
        setTimetableLoginRequired(false)
        campusStartupRefreshDone = false
        timetableLoginTrigger.value = 0
        campusLoginTrigger.value = 0
        timetableRefreshTrigger.value = false
    }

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

    internal fun rememberVerifiedTimetableLogin(credential: TimetableCredential, revision: Long): Job {
        val account = sessions.timetableScope()
        return scope.launch(Dispatchers.IO) {
            try {
                timetableImporter.verifyAcademicSession()
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                return@launch
            }
            val result = synchronized(SessionKind.TIMETABLE) {
                if (!consent.allows(SessionKind.TIMETABLE) || account != sessions.timetableScope()) return@launch
                val saved = timetableCredential.saveIfCurrent(credential, revision)
                setTimetableLoginRequired(false)
                saved
            }
            if (result == TimetableCredentialSave.Failed) withContext(Dispatchers.Main) {
                Toast.makeText(appContext, R.string.login_remember_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private val academicRecoveryMutex = kotlinx.coroutines.sync.Mutex()
    @Volatile private var academicRestoration = Any()
    private var restoredAccount = ""
    private var lastFailedRevision: Long? = null
    private var retryAfter = 0L

    internal suspend fun <T> readAcademicPage(
        activity: android.app.Activity?,
        explicit: Boolean = false,
        read: suspend () -> T,
    ): T {
        val kind = SessionKind.TIMETABLE
        val revision = timetableCredential.revision()
        val restoration = academicRestoration
        var account = sessions.timetableScope()
        fun isCurrent() = consent.allows(kind) && timetableCredential.revision() == revision &&
            sessions.timetableScope() == account

        val result = readWithSessionRecovery({
            if (!isCurrent()) throw SessionExpiredException()
            read().also { if (!isCurrent()) throw SessionExpiredException() }
        }) {
            academicRecoveryMutex.withLock {
                if (!consent.allows(kind) || timetableCredential.revision() != revision) return@withLock false
                if (academicRestoration !== restoration) {
                    val currentAccount = sessions.timetableScope()
                    if (currentAccount != restoredAccount || (account.isNotEmpty() && currentAccount != account) ||
                        !sessions.has(kind)) return@withLock false
                    account = currentAccount
                    return@withLock true
                }
                if (activity == null || !isCurrent() ||
                    (!explicit && lastFailedRevision == revision && android.os.SystemClock.elapsedRealtime() < retryAfter)
                ) return@withLock false
                val saved = withContext(Dispatchers.IO) { timetableCredential.load() } ?: return@withLock false
                val stillCurrent = { isCurrent() && (account.isEmpty() || sessions.matchesLogin(saved.username)) }
                if (!stillCurrent()) return@withLock false
                val restored = com.sztu.life.login.restoreAcademicLogin(activity, saved, stillCurrent)
                if (restored && sessions.matchesLogin(saved.username)) {
                    account = sessions.timetableScope()
                    restoredAccount = account
                    academicRestoration = Any()
                    lastFailedRevision = null
                    true
                } else {
                    lastFailedRevision = revision
                    retryAfter = android.os.SystemClock.elapsedRealtime() + 60_000
                    false
                }
            }
        }
        if (result != null && result != TimetableRefreshResult.Failure && result != TimetableRefreshResult.Superseded &&
            isCurrent()) {
            setTimetableLoginRequired(false)
        }
        return result
    }

    internal suspend fun signInWithSavedTimetableLogin(activity: android.app.Activity): Boolean =
        try {
            readAcademicPage(activity, explicit = true) { timetableImporter.verifyAcademicSession() }
            true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            false
        }

    internal suspend fun refreshTimetableWithSavedLogin(activity: android.app.Activity?): TimetableRefreshResult =
        try {
            readAcademicPage(activity, explicit = true) {
                val result = timetableImporter.refresh()
                if (result == TimetableRefreshResult.SessionExpired) throw SessionExpiredException()
                result
            }
        } catch (_: SessionExpiredException) {
            TimetableRefreshResult.SessionExpired
        }

    internal fun refreshTimetableAfterSignIn() {
        scope.launch {
            when (timetableImporter.refresh()) {
                is TimetableRefreshResult.Success -> setTimetableLoginRequired(false)
                TimetableRefreshResult.SessionExpired -> setTimetableLoginRequired(true)
                TimetableRefreshResult.Failure, TimetableRefreshResult.Superseded -> Unit
            }
        }
    }

    // These read persisted schedules, commit alarm revisions and contact system services.
    // Keep them off the first frame and independent of the lifetime of the Activity.
    internal fun refreshOnResume() {
        scope.launch(Dispatchers.IO) {
            try {
                com.sztu.life.notification.ReminderScheduler.reschedule(appContext)
            } finally {
                requestTimetableWidgetRefresh(appContext)
            }
        }
    }

    /** The store reconciles reminders on commit. Refresh the widget from that same file. */
    internal fun refreshPersonalScheduleSurfaces() {
        requestTimetableWidgetRefresh(appContext)
    }

    /** Sign out and forget this account while preserving the imported timetable. */
    internal suspend fun forgetTimetableLogin(): Boolean = withContext(Dispatchers.IO) {
        if (!timetableCredential.clear()) return@withContext false
        sessions.clear(SessionKind.TIMETABLE)
        accounts.clear(AccountKind.TIMETABLE)
        WebCookieCleaner.clear(SessionKind.TIMETABLE)
        setTimetableLoginRequired(false)
        true
    }

    /** Clear imported timetable and auth; personal schedule entries are stored separately. */
    private var clearTimetableJob: Job? = null

    fun clearTimetableData() {
        if (clearTimetableJob?.isActive == true) return
        clearTimetableJob = scope.launch(Dispatchers.IO) {
            val cleared = runCatching {
                synchronized(SessionKind.TIMETABLE) {
                    sessions.clear(SessionKind.TIMETABLE)
                    timetableStore.clear()
                    pendingTimetableChanges.value = null
                    accounts.clear(AccountKind.TIMETABLE)
                    check(timetableCredential.clear())
                    setTimetableLoginRequired(false)
                    WebCookieCleaner.clear(SessionKind.TIMETABLE)
                }
            }.isSuccess
            if (!cleared) withContext(Dispatchers.Main) {
                Toast.makeText(appContext, R.string.settings_clear_timetable_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }

    internal fun syncTimetableBaseline() {
        scope.launch(Dispatchers.IO) {
            runCatching { com.sztu.life.timetable.sync.SemesterApi.syncBaseline(this@SztuServices) }
        }
    }
}

internal suspend fun <T> readWithSessionRecovery(read: suspend () -> T, restore: suspend () -> Boolean): T =
    try {
        read()
    } catch (expired: SessionExpiredException) {
        if (!restore()) throw expired
        read()
    }
