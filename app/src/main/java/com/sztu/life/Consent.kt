package com.sztu.life

import android.content.Context
import com.sztu.life.session.SessionKind
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal enum class ConsentStep { TERMS, CARD }

internal data class ConsentState(
    val decision: Int = 0,
    val card: Boolean = false,
    val pending: SessionKind? = null,
) {
    val accepted get() = decision == VERSION
    fun allows(kind: SessionKind) = accepted && (kind == SessionKind.TIMETABLE || card)
    val step: ConsentStep? get() = when {
        !accepted && (decision != -VERSION || pending != null) -> ConsentStep.TERMS
        pending == SessionKind.CAMPUS_CARD && !card -> ConsentStep.CARD
        else -> null
    }

    fun answer(agree: Boolean): ConsentState = when (step) {
        ConsentStep.TERMS -> if (agree) ConsentState(VERSION, pending = pending) else declined()
        ConsentStep.CARD -> if (agree) copy(card = true) else copy(pending = null)
        null -> this
    }

    companion object {
        const val VERSION = 1
        fun declined() = ConsentState(-VERSION)
    }
}

internal class Consent(context: Context) {
    private val prefs = context.getSharedPreferences("online_consent", Context.MODE_PRIVATE)
    private val current = MutableStateFlow(ConsentState(
        prefs.getInt("terms", 0), prefs.getInt("card", 0) == ConsentState.VERSION,
    ))
    val state = current.asStateFlow()
    fun allows(kind: SessionKind) = state.value.allows(kind)

    // Record only the requested destination, never a password or an Activity callback.
    fun request(kind: SessionKind): Boolean {
        if (allows(kind)) return true
        current.value = current.value.copy(pending = kind)
        return false
    }

    fun answer(agree: Boolean) = persist(current.value.answer(agree))
    fun withdraw() = persist(ConsentState.declined())

    fun consume(): SessionKind? {
        val snapshot = current.value
        val kind = snapshot.pending ?: return null
        if (!snapshot.allows(kind)) return null
        current.value = snapshot.copy(pending = null)
        return kind
    }

    private fun persist(next: ConsentState) {
        prefs.edit().putInt("terms", next.decision)
            .putInt("card", if (next.card) ConsentState.VERSION else 0).apply()
        current.value = next
    }
}
