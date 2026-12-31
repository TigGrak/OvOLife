package com.sztu.life.campuscard

import android.os.SystemClock
import com.sztu.life.account.AccountKind
import com.sztu.life.account.SecureAccountStore
import com.sztu.life.net.HttpClients
import com.sztu.life.net.SessionCookieJar
import com.sztu.life.net.SessionExpiredException
import com.sztu.life.net.WebCookieCleaner
import com.sztu.life.session.SessionKind
import com.sztu.life.session.SessionPersistence
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal const val CAMPUS_QR_VALID_MS = 60_000L

private val campusPollingBase by lazy(HttpClients::base)

internal fun campusPollingClient(sessions: SessionPersistence) =
    campusPollingBase.newBuilder().cookieJar(SessionCookieJar(sessions, SessionKind.CAMPUS_CARD)).build()

data class CampusCardData(
    val balance: String,
    val qrImageBase64: String,
    val qrPayload: String? = null,
    val refreshing: Boolean = false,
    val updatedAtElapsedMs: Long? = null,
    val refreshFailed: Boolean = false,
) {
    internal fun freshAt(now: Long): Boolean = updatedAtElapsedMs?.let {
        now - it in 0 until CAMPUS_QR_VALID_MS
    } == true && (!qrPayload.isNullOrBlank() || qrImageBase64.isNotBlank())

    internal fun withoutExpiredQr(now: Long): CampusCardData =
        if (freshAt(now)) this else copy(qrImageBase64 = "", qrPayload = null)
}

sealed interface CampusCardState {
    data object LoggedOut : CampusCardState
    data object Loading : CampusCardState
    data class Ready(val data: CampusCardData) : CampusCardState
    data object Failed : CampusCardState
}

/** One process-owned refresh at a time. No wakeup alarms, service, or persisted code. */
class CampusCardController internal constructor(
    private val scope: CoroutineScope,
    private val hasSession: () -> Boolean,
    private val fetch: suspend (CampusCardCodeCache) -> CampusCardSnapshot,
    private val clearSession: () -> Unit,
    internal val elapsedMs: () -> Long,
    private val reportError: (Exception) -> Unit,
) {
    constructor(accountStore: SecureAccountStore, sessions: SessionPersistence, scope: CoroutineScope, allowed: () -> Boolean) : this(
        scope,
        { allowed() && sessions.has(SessionKind.CAMPUS_CARD) },
        { cache ->
            CampusCardHttpClient(campusPollingClient(sessions), codeCache = cache).fetch()
        },
        {
            sessions.clear(SessionKind.CAMPUS_CARD)
            accountStore.clear(AccountKind.CAMPUS_CARD)
            WebCookieCleaner.clear(SessionKind.CAMPUS_CARD)
        },
        SystemClock::elapsedRealtime,
        { android.util.Log.w("CampusCard", "Refresh failed: ${it.javaClass.simpleName}") },
    )

    private val _state = MutableStateFlow<CampusCardState>(CampusCardState.LoggedOut)
    val state: StateFlow<CampusCardState> = _state.asStateFlow()
    private var codeCache = CampusCardCodeCache()
    private var generation = 0L
    private var request: Job? = null
    private var timer: Job? = null
    private var activated = false
    private var foreground = true

    /** Preserve the existing startup prefetch, but don't poll for someone who never opens the card. */
    @Synchronized fun restoreSession() {
        if (_state.value === CampusCardState.LoggedOut) requestLocked(force = false)
    }

    // Consent can resume a login request while the startup restore is still in flight.
    internal suspend fun needsLoginAfterConsent(): Boolean {
        val pending = synchronized(this) {
            restoreSession()
            request
        }
        pending?.join()
        return state.value === CampusCardState.LoggedOut
    }

    @Synchronized fun onCardVisible() {
        activated = true
        requestLocked(force = false)
    }

    // Finish a current fetch, but do not keep a minute timer running behind a stopped UI.
    @Synchronized fun onAppStopped() {
        foreground = false
        timer?.cancel()
        timer = null
    }

    @Synchronized fun onAppResumed() {
        foreground = true
        if (activated) requestLocked(force = false)
    }

    @Synchronized fun onLoginSuccess() {
        // Discard any previous account's in-flight request and code cache before fetching.
        stopLocked(CampusCardState.Loading)
        refresh()
    }

    @Synchronized fun refresh() {
        activated = true
        requestLocked(force = true)
    }

    // Keep the previous input in memory only while fetching, for the non-scannable veil.
    // It is never a fresh result and an expired input is discarded on failure or logout.
    private fun requestLocked(force: Boolean) {
        val data = (_state.value as? CampusCardState.Ready)?.data
        val now = elapsedMs()
        if (request != null) return
        if (!force && data != null && data.freshAt(now)) {
            if (activated && timer == null) scheduleLocked(CAMPUS_QR_VALID_MS - (now - data.updatedAtElapsedMs!!))
            return
        }
        timer?.cancel()
        timer = null
        val id = ++generation
        val cache = codeCache // an old request must never replenish the next session's queue
        if (data != null) {
            _state.value = CampusCardState.Ready(data.copy(refreshing = true, refreshFailed = false))
        }
        val job = scope.launch(start = CoroutineStart.LAZY) {
            try {
                if (!hasSession()) {
                    synchronized(this@CampusCardController) { if (generation == id) stopLocked() }
                    return@launch
                }
                synchronized(this@CampusCardController) {
                    if (generation != id) return@launch
                    if (_state.value !is CampusCardState.Ready) _state.value = CampusCardState.Loading
                }
                val result = fetch(cache)
                synchronized(this@CampusCardController) {
                    if (generation != id) return@launch
                    _state.value = CampusCardState.Ready(CampusCardData(
                        balance = result.balance, qrImageBase64 = result.qrImageBase64,
                        qrPayload = result.qrPayload, updatedAtElapsedMs = elapsedMs(),
                    ))
                    request = null
                    if (activated) scheduleLocked(CAMPUS_QR_VALID_MS)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (expired: SessionExpiredException) {
                synchronized(this@CampusCardController) {
                    if (generation == id) {
                        stopLocked()
                        clearSession()
                    }
                }
            } catch (error: Exception) {
                synchronized(this@CampusCardController) {
                    if (generation != id) return@launch
                    reportError(error)
                    val time = elapsedMs()
                    val previous = (_state.value as? CampusCardState.Ready)?.data
                    val valid = previous?.withoutExpiredQr(time)?.copy(refreshing = false, refreshFailed = true)
                    _state.value = valid?.let { CampusCardState.Ready(it) } ?: CampusCardState.Failed
                    request = null
                    // A failed refresh neither extends an old code's lifetime nor spins in a retry loop.
                    if (activated) scheduleLocked(if (valid != null && valid.freshAt(time))
                        CAMPUS_QR_VALID_MS - (time - valid.updatedAtElapsedMs!!) else CAMPUS_QR_VALID_MS)
                }
            }
        }
        request = job
        job.start()
    }

    private fun scheduleLocked(afterMs: Long) {
        if (!foreground) return
        timer?.cancel()
        val id = generation
        timer = scope.launch {
            delay(afterMs.coerceAtLeast(1L))
            synchronized(this@CampusCardController) {
                if (generation == id && activated && timer === coroutineContext[Job]) {
                    timer = null
                    requestLocked(force = false)
                }
            }
        }
    }

    private fun stopLocked(nextState: CampusCardState = CampusCardState.LoggedOut) {
        ++generation
        activated = false
        timer?.cancel()
        timer = null
        request?.cancel()
        request = null
        codeCache.clear()
        codeCache = CampusCardCodeCache()
        _state.value = nextState
    }

    @Synchronized fun logout() {
        stopLocked()
        clearSession()
    }
}
