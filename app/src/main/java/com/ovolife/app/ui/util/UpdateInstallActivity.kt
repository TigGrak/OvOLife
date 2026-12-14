package com.ovolife.app.ui.util

import android.os.Bundle
import androidx.activity.ComponentActivity

/**
 * Small trampoline Activity launched from the download-complete notification. Starting the
 * installer from an Activity (user tap) avoids Android's background-activity-start restriction.
 */
class UpdateInstallActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        UpdateDownloader.install(this)
        finish()
    }
}
