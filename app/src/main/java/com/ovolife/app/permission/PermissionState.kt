package com.ovolife.app.permission

data class PermissionState(
    val storage: Boolean = false,
    val notification: Boolean = false,
    val microphone: Boolean = false,
    val batteryWhitelist: Boolean = false,
    val overlay: Boolean = false,
) {
    val requiredGranted: Boolean
        // Only POST_NOTIFICATIONS is a required runtime permission for the app's real features.
        get() = notification
}

