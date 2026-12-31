package com.ovolife.app.ui.navigation3

import android.os.Parcelable
import top.yukonga.miuix.kmp.nav.core.NavKey
import kotlinx.parcelize.Parcelize
import kotlinx.serialization.Serializable

/**
 * Type-safe navigation keys for miuix-nav.
 * Each destination is a NavKey (data object/data class) and can be saved/restored in the back stack.
 */
@Serializable
sealed interface Route : NavKey, Parcelable {
    @Parcelize
    @Serializable
    data object Main : Route

    @Parcelize
    @Serializable
    data object About : Route

    @Parcelize
    @Serializable
    data object Terms : Route

    @Parcelize
    @Serializable
    data object OpenSource : Route

    @Parcelize
    @Serializable
    data object License : Route

    @Parcelize
    @Serializable
    data object Wallet : Route

    @Parcelize
    @Serializable
    data object TrainingPlan : Route

    @Parcelize
    @Serializable
    data object StudyProgress : Route

    @Parcelize
    @Serializable
    data object ColorPalette : Route

    @Parcelize
    @Serializable
    data class ScheduleEditor(
        val date: String,
        val eventId: String = "",
        val courseId: String = "",
        val week: Int = 0,
        val occurrence: String = "",
    ) : Route

    @Parcelize
    @Serializable
    data class ScheduleOccurrences(val editor: ScheduleEditor) : Route
}

