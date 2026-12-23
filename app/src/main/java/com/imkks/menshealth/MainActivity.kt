package com.imkks.menshealth

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.imkks.menshealth.domain.Profile
import com.imkks.menshealth.ui.AppNav
import com.imkks.menshealth.ui.theme.MensHealthTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val repo = (application as MensHealthApp).repository
        setContent {
            val profile by repo.profile.collectAsState(initial = Profile())
            MensHealthTheme(mode = profile.themeMode) {
                AppNav(repository = repo, initialAction = intent?.getStringExtra("action"))
            }
        }
    }
}
