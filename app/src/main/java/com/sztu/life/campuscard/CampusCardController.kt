package com.sztu.life.campuscard

import com.sztu.life.account.AccountKind
import com.sztu.life.account.SecureAccountStore
import com.sztu.life.net.HttpClients
import com.sztu.life.net.SessionCookieJar
import com.sztu.life.net.SessionExpiredException
import com.sztu.life.net.WebCookieCleaner
import com.sztu.life.session.SessionKind
import com.sztu.life.session.SessionPersistence
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class CampusCardData(
    val balance: String,
    val qrImageBase64: String,
    val qrPayload: String? = null,
    val refreshing: Boolean = false,
)

sealed interface CampusCardState {
    data object LoggedOut : CampusCardState
    data object Loading : CampusCardState
    data class Ready(val data: CampusCardData) : CampusCardState
    data object Failed : CampusCardState
}

/** Holds campus-card state and refreshes it through native HTTP using the saved session cookie. */
class CampusCardController(
    private val accountStore: SecureAccountStore,
    private val sessions: SessionPersistence,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow<CampusCardState>(CampusCardState.LoggedOut)
    val state: StateFlow<CampusCardState> = _state.asStateFlow()
    private var refreshJob: Job? = null
    private val codeCache = CampusCardCodeCache()

    fun hasSession(): Boolean = sessions.has(SessionKind.CAMPUS_CARD)

    fun restoreSession() {
        if (hasSession() && _state.value is CampusCardState.LoggedOut) refresh()
    }

    fun refresh() {
        if (refreshJob?.isActive == true) return
        refreshJob = scope.launch {
            val current = _state.value
            if (!hasSession()) {
                _state.value = CampusCardState.LoggedOut
                return@launch
            }
            _state.value = if (current is CampusCardState.Ready) {
                current.copy(data = current.data.copy(refreshing = true))
            } else {
                CampusCardState.Loading
            }
            val jar = SessionCookieJar(sessions, SessionKind.CAMPUS_CARD)
            val client = HttpClients.base().newBuilder().cookieJar(jar).build()
            try {
                val snapshot = CampusCardHttpClient(client, codeCache = codeCache).fetch()
                _state.value = CampusCardState.Ready(
                    CampusCardData(
                        balance = snapshot.balance,
                        qrImageBase64 = snapshot.qrImageBase64,
                        qrPayload = snapshot.qrPayload,
                    ),
                )
            } catch (error: CancellationException) {
                throw error
            } catch (error: SessionExpiredException) {
                ensureActive()
                sessions.clear(SessionKind.CAMPUS_CARD)
                accountStore.clear(AccountKind.CAMPUS_CARD)
                WebCookieCleaner.clear(SessionKind.CAMPUS_CARD)
                codeCache.clear()
                _state.value = CampusCardState.LoggedOut
            } catch (error: Exception) {
                ensureActive()
                android.util.Log.w("CampusCard", "Refresh failed: ${error.javaClass.simpleName}")
                _state.value = if (current is CampusCardState.Ready) {
                    current.copy(data = current.data.copy(refreshing = false))
                } else {
                    CampusCardState.Failed
                }
            }
        }
    }

    fun logout() {
        refreshJob?.cancel()
        refreshJob = null
        sessions.clear(SessionKind.CAMPUS_CARD)
        accountStore.clear(AccountKind.CAMPUS_CARD)
        WebCookieCleaner.clear(SessionKind.CAMPUS_CARD)
        codeCache.clear()
        _state.value = CampusCardState.LoggedOut
    }
}
