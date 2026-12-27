package com.music.bitchord.ui.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.bitchord.R
import com.music.bitchord.auth.CapturedSession
import com.music.bitchord.auth.WebSessionMode
import com.music.bitchord.auth.YtMusicLoginScreen
import com.music.bitchord.looks.BrioTokens
import com.music.bitchord.looks.brioLetters

/** Where a sign-in is. In every one but [PAGE] Brio's room stands in front of Google's page, which stays loaded behind it. */
enum class SignInAt { LOADING, PAGE, CHECKING, NO_PAGE, NO_PROFILE, NO_ACCOUNT }

/** The page reports a failed load as finished too, right after the failure: that must not hide what went wrong. */
internal fun SignInAt.pageShown() = if (this == SignInAt.LOADING) SignInAt.PAGE else this

/** A page that fails while the account is being checked, or while another message stands, changes nothing. */
internal fun SignInAt.pageFailed() = if (this == SignInAt.LOADING || this == SignInAt.PAGE) SignInAt.NO_PAGE else this

/**
 * Google's own sign-in page inside Brio's frame. What is read from it, when, and how it is checked is [YtMusicLoginScreen]'s
 * and the caller's business, as before; this only shows where it stands.
 */
@Composable
fun BrioSignIn(
    mode: WebSessionMode,
    cookie: String?,
    /** Checks and keeps the session; answers whether it was good. */
    onSession: (CapturedSession, (Boolean) -> Unit) -> Unit,
    onClose: () -> Unit,
) {
    BackHandler(onBack = onClose)
    var at by remember(mode) { mutableStateOf(SignInAt.LOADING) }
    var profileReady by remember(mode) { mutableStateOf(false) }
    // Counted, not switched, so a second try after a failed one is still a new request.
    var capture by remember(mode) { mutableIntStateOf(0) }
    var reload by remember(mode) { mutableIntStateOf(0) }
    val title = stringResource(if (mode == WebSessionMode.SIGN_IN) R.string.sign_in_youtube_music else R.string.choose_profile)
    Box(Modifier.fillMaxSize().background(Room).inFront(title, remember { FocusRequester() }, at == SignInAt.PAGE, holds = at == SignInAt.PAGE)) {
        // While Brio speaks, neither TalkBack nor the Tab key wanders to the page behind.
        val behind = if (at == SignInAt.PAGE) Modifier else Modifier.clearAndSetSemantics { }.focusProperties { canFocus = false }
        Column(behind.fillMaxSize().windowInsetsPadding(com.music.bitchord.ui.components.horizontalSafeInsets)) {
            SignInBar(title, profileReady, onUse = { at = SignInAt.CHECKING; capture++ }, onClose)
            YtMusicLoginScreen(
                mode, cookie, captureRequest = capture, reloadRequest = reload,
                modifier = Modifier.navigationBarsPadding().imePadding(),
                onPageReady = { profileReady = it },
                onPageShown = { at = at.pageShown() },
                onPageFailed = { at = at.pageFailed() },
                onCaptureUnavailable = { at = SignInAt.NO_PROFILE },
                onCaptured = { session -> onSession(session) { good -> if (!good) at = SignInAt.NO_ACCOUNT } },
            )
        }
        if (at != SignInAt.PAGE) SignInRoom(at, mode, onRetry = { if (at == SignInAt.NO_PAGE) { at = SignInAt.LOADING; reload++ } else at = SignInAt.PAGE }, onClose)
    }
}

@Composable
private fun SignInBar(title: String, profileReady: Boolean, onUse: () -> Unit, onClose: () -> Unit) = Row(
    Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically,
) {
    val letters = brioLetters()
    IconButton(onClose) { Icon(Icons.Rounded.Close, stringResource(R.string.close), tint = Ink) }
    Column(Modifier.weight(1f)) {
        Text(title, style = TextStyle(Ink, BrioTokens.TYPE_BODY.sp, FontWeight.Medium, fontFamily = letters))
        if (profileReady) Text(stringResource(R.string.switch_profile_hint), style = TextStyle(InkQuiet, BrioTokens.TYPE_SMALL.sp, fontFamily = letters))
    }
    if (profileReady) TextButton(onUse) { Text(stringResource(R.string.use_this_profile), style = TextStyle(Brass, 15.sp, FontWeight.Medium, fontFamily = letters)) }
}

/** What Brio says while it waits for the page or the account, and when one of them fails. */
@Composable
fun SignInRoom(at: SignInAt, mode: WebSessionMode, onRetry: () -> Unit, onClose: () -> Unit) {
    val close: @Composable () -> Unit = { QuietKey(stringResource(R.string.cancel), onClose) }
    val again: @Composable (Int) -> Unit = { MainKey(stringResource(it), onRetry) }
    WelcomeStage(
        when (at) {
            SignInAt.LOADING, SignInAt.PAGE -> WelcomePage(at, 0.34f, stringResource(if (mode == WebSessionMode.SIGN_IN) R.string.sign_in_loading else R.string.choose_profile)) { close() }
            // Nothing to press: the answer comes within seconds, and Back still leaves.
            SignInAt.CHECKING -> WelcomePage(at, 0.5f, stringResource(R.string.sign_in_checking)) { }
            SignInAt.NO_PAGE -> WelcomePage(at, 0.34f, stringResource(R.string.sign_in_no_page), stringResource(R.string.sign_in_no_page_help), alert = true) { again(R.string.try_again); close() }
            SignInAt.NO_PROFILE -> WelcomePage(at, 0.34f, stringResource(R.string.profile_unavailable), stringResource(R.string.sign_in_no_profile_help)) { again(R.string.sign_in_to_page); close() }
            SignInAt.NO_ACCOUNT -> WelcomePage(at, 0.34f, stringResource(R.string.sign_in_no_account), stringResource(R.string.sign_in_no_account_help), alert = true) { again(R.string.sign_in_to_page); close() }
        },
    )
}
