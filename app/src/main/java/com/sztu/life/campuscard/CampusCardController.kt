package com.sztu.life.campuscard

import com.sztu.life.account.SecureAccountStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class CampusCardData(
    val balance: String,
    val qrImageBase64: String,
    val refreshing: Boolean = false,
)

sealed interface CampusCardState {
    data object LoggedOut : CampusCardState
    data object Loading : CampusCardState
    data class LoginRequired(
        val captchaBase64: String,
        val message: String?,
        val token: Long = System.nanoTime(),
    ) : CampusCardState

    data class Ready(val data: CampusCardData) : CampusCardState
    data class Failed(val message: String) : CampusCardState
}

/** Holds campus-card state; the WebView session lives in the foreground activity. */
class CampusCardController(
    private val accountStore: SecureAccountStore,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow<CampusCardState>(CampusCardState.LoggedOut)
    val state: StateFlow<CampusCardState> = _state.asStateFlow()

    fun savedUsername(): String =
        accountStore.username(com.sztu.life.account.AccountKind.CAMPUS_CARD).orEmpty()

    fun loading() {
        _state.value = CampusCardState.Loading
    }

    fun requireCaptcha(base64: String, message: String?) {
        _state.value = CampusCardState.LoginRequired(base64, message)
    }

    fun ready(balance: String, qrImageBase64: String) {
        _state.value = CampusCardState.Ready(
            CampusCardData(balance = balance, qrImageBase64 = qrImageBase64, refreshing = false),
        )
    }

    fun beginRefresh() {
        val current = _state.value
        _state.value = if (current is CampusCardState.Ready) {
            current.copy(data = current.data.copy(refreshing = true))
        } else {
            CampusCardState.Loading
        }
    }

    fun refreshFinished() {
        val current = _state.value
        if (current is CampusCardState.Ready && current.data.refreshing) {
            _state.value = current.copy(data = current.data.copy(refreshing = false))
        }
    }

    fun error(message: String) {
        _state.value = CampusCardState.Failed(message)
    }

    fun logout() {
        accountStore.clear(com.sztu.life.account.AccountKind.CAMPUS_CARD)
        _state.value = CampusCardState.LoggedOut
    }

    fun saveAccount(username: String, password: String) {
        scope.launch {
            accountStore.save(com.sztu.life.account.AccountKind.CAMPUS_CARD, username, password)
        }
    }
}


