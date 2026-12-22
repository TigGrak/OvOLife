package com.ovolife.app.ui.util

import android.os.Bundle
import androidx.activity.ComponentActivity

/**
 * Small trampoline Activity launched from the download-complete notification. Starting the
 * installer from an Activity (user tap) avoids Android's background-activity-start restriction.
 */
class UpdateInstallActivity : ComponentActivity() {
    private val sources = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(),
    ) {
        UpdateDownloader.install(this)
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) return
        if (packageManager.canRequestPackageInstalls()) {
            UpdateDownloader.install(this)
            finish()
        } else {
            runCatching { sources.launch(UpdateDownloader.sourcesIntent(this)) }.onFailure { finish() }
        }
    }
}
