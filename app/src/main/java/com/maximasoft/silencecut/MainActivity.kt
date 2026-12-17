package com.maximasoft.silencecut

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.content.IntentCompat
import com.maximasoft.silencecut.ui.navigation.AppNav
import com.maximasoft.silencecut.ui.theme.SilenceCutTheme
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {
    /** A file that arrived through Share / Open with, waiting to be opened. */
    val incoming = MutableStateFlow<Uri?>(null)
    /** A result to open (tap on the "done" notification). */
    val openResult = MutableStateFlow<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) handle(intent)
        App.of(this).ads.gatherConsent(this)
        setContent {
            SilenceCutTheme { AppNav(this) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent?) {
        intent ?: return
        val uri: Uri? = when (intent.action) {
            Intent.ACTION_SEND -> IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
            Intent.ACTION_VIEW -> intent.data
            else -> null
        }
        if (uri != null) incoming.value = uri
        val id = intent.getLongExtra(EXTRA_RESULT_ID, -1)
        if (id > 0) openResult.value = id
    }

    companion object {
        const val EXTRA_RESULT_ID = "resultId"
    }
}
