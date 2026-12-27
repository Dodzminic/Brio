package com.music.bitchord.ui.preview

import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.music.bitchord.auth.WebSessionMode
import com.music.bitchord.ui.onboarding.OnboardingScreen
import com.music.bitchord.ui.onboarding.SignInAt
import com.music.bitchord.ui.onboarding.SignInRoom
import com.music.bitchord.ui.onboarding.WelcomeStep

/**
 * Shows one welcome or sign-in screen without an account, so each can be looked at:
 * `adb shell am start -S -n <app id>/com.music.bitchord.ui.preview.WelcomePreviewActivity --es page NO_PAGE`.
 * `page` is a [WelcomeStep] or a [SignInAt]; `--es account Alex` pretends to be signed in. Nothing is saved.
 */
class WelcomePreviewActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        val page = intent.getStringExtra("page") ?: WelcomeStep.WELCOME.name
        val account = intent.getStringExtra("account").orEmpty()
        setContent {
            val sign = SignInAt.entries.firstOrNull { it.name == page }
            var signedIn by remember { mutableStateOf(account.isNotEmpty()) }
            if (sign != null) SignInRoom(sign, WebSessionMode.SIGN_IN, {}, ::finish)
            else OnboardingScreen(signedIn, if (signedIn) account else "", "", {}, { signedIn = true }, ::finish, start = WelcomeStep.valueOf(page))
        }
    }
}
