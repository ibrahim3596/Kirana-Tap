package com.retailpos.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentActivity
import com.retailpos.app.cloud.OAuthCallbackBus
import com.retailpos.app.ui.RetailPosApp
import com.retailpos.app.ui.theme.RetailPosTheme

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) {
            emitIfOAuthCallback(intent)
        }
        setContent {
            RetailPosTheme {
                RetailPosApp()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        emitIfOAuthCallback(intent)
    }

    private fun emitIfOAuthCallback(intent: Intent?) {
        val uri = intent?.data ?: return
        val isOAuthCallback =
            uri.scheme == "retailpos" &&
                uri.host == "auth" &&
                uri.path?.startsWith("/callback") == true
        if (isOAuthCallback) {
            OAuthCallbackBus.emit(uri)
            intent.data = null
        }
    }
}
