package com.retailpos.app

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.fragment.app.FragmentActivity
import com.retailpos.app.ui.RetailPosApp
import com.retailpos.app.ui.theme.RetailPosTheme

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            RetailPosTheme {
                RetailPosApp()
            }
        }
    }
}
