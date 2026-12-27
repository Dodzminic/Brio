package com.music.bitchord.ui.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.bitchord.R
import com.music.bitchord.looks.BrioTokens
import com.music.bitchord.looks.brioLetters

enum class WelcomeStep { WELCOME, CONNECT, NAME, READY }

/** Who is signed in already is not asked to connect again. */
internal fun WelcomeStep.next(signedIn: Boolean): WelcomeStep = when (this) {
    WelcomeStep.WELCOME -> if (signedIn) WelcomeStep.NAME else WelcomeStep.CONNECT
    WelcomeStep.CONNECT -> WelcomeStep.NAME
    WelcomeStep.NAME, WelcomeStep.READY -> WelcomeStep.READY
}

internal fun WelcomeStep.before(signedIn: Boolean): WelcomeStep? = when (this) {
    WelcomeStep.WELCOME -> null
    WelcomeStep.CONNECT -> WelcomeStep.WELCOME
    WelcomeStep.NAME -> if (signedIn) WelcomeStep.WELCOME else WelcomeStep.CONNECT
    WelcomeStep.READY -> WelcomeStep.NAME
}

/**
 * Brio's welcome, shown once: hello, the account, a name for listening together, ready. Only hello and ready have to be
 * passed; the account and the name can be skipped, and both are in Settings later.
 */
@Composable
fun OnboardingScreen(
    signedIn: Boolean,
    /** The signed-in account's name, or empty. */
    accountName: String,
    /** The name for listening together that was saved before, or empty. */
    savedName: String,
    onNameChosen: (String) -> Unit,
    onSignIn: () -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
    /** The sign-in stands in front of it. */
    covered: Boolean = false,
    start: WelcomeStep = WelcomeStep.WELCOME,
) {
    var step by rememberSaveable { mutableStateOf(start) }
    var name by rememberSaveable { mutableStateOf(savedName) }
    val focus = LocalFocusManager.current
    LaunchedEffect(accountName) { if (name.isBlank()) name = accountName.take(NAME_LIMIT) }
    // The account landing moves the welcome on by itself.
    LaunchedEffect(signedIn, step) { if (signedIn && step == WelcomeStep.CONNECT) step = WelcomeStep.NAME }
    val back = step.before(signedIn)
    BackHandler(back != null && !covered) { back?.let { step = it } }
    val goOn = { focus.clearFocus(); step = step.next(signedIn) }
    val keep = { name.trim().takeIf { it.isNotEmpty() }?.let { onNameChosen(it); goOn() }; Unit }

    val page = when (step) {
        WelcomeStep.WELCOME -> WelcomePage(step, 0f, stringResource(R.string.brio_tagline), stringResource(R.string.onboarding_subheading)) {
            MainKey(stringResource(R.string.onboarding_start), goOn)
        }
        WelcomeStep.CONNECT -> WelcomePage(
            step, 0.34f, stringResource(R.string.onboarding_connect_title), stringResource(R.string.onboarding_connect_body), stringResource(R.string.onboarding_connect_note),
            onBack = { step = WelcomeStep.WELCOME },
        ) {
            GoogleKey(stringResource(R.string.onboarding_sign_in_google), onSignIn)
            QuietKey(stringResource(R.string.onboarding_skip_sign_in), goOn)
        }
        WelcomeStep.NAME -> WelcomePage(
            step, 0.67f, stringResource(R.string.onboarding_name_prompt), note = stringResource(R.string.onboarding_name_footer), onBack = { back?.let { step = it } },
        ) {
            NameField(name, { name = it.take(NAME_LIMIT) }, keep)
            MainKey(stringResource(R.string.onboarding_next), keep, enabled = name.isNotBlank())
            QuietKey(stringResource(R.string.onboarding_skip), goOn)
        }
        WelcomeStep.READY -> WelcomePage(
            step, 1f, stringResource(R.string.onboarding_ready_title),
            if (signedIn && accountName.isNotBlank()) stringResource(R.string.onboarding_ready_account, accountName) else stringResource(R.string.onboarding_ready_local),
        ) { MainKey(stringResource(R.string.onboarding_play), onFinish) }
    }
    WelcomeStage(page, modifier, resting = covered)
}

@Composable
private fun NameField(value: String, onValueChange: (String) -> Unit, onDone: () -> Unit) {
    val touch = remember { MutableInteractionSource() }
    val focused by touch.collectIsFocusedAsState()
    val style = TextStyle(Ink, 20.sp, FontWeight.Medium, fontFamily = brioLetters())
    val shape = RoundedCornerShape(BrioTokens.SIZE_CORNER.dp)
    val hint = stringResource(R.string.onboarding_name_hint)
    BasicTextField(
        value, onValueChange,
        Modifier.fillMaxWidth().semantics { contentDescription = hint },
        textStyle = style, singleLine = true, cursorBrush = SolidColor(Brass), interactionSource = touch,
        keyboardOptions = KeyboardOptions(KeyboardCapitalization.Words, autoCorrectEnabled = false, imeAction = ImeAction.Next),
        keyboardActions = KeyboardActions(onNext = { onDone() }),
    ) { field ->
        Box(
            Modifier.heightIn(min = BrioTokens.SIZE_CONTROL.dp).background(Panel, shape).border(if (focused) BrioTokens.SIZE_RING.dp else 1.dp, if (focused) Brass else Edge, shape)
                .padding(horizontal = 18.dp, vertical = 14.dp),
            Alignment.CenterStart,
        ) {
            if (value.isEmpty()) Text(hint, style = style, color = InkQuiet, maxLines = 1)
            field()
        }
    }
}

/** Long enough for a full name; the party server keeps the first 80. */
private const val NAME_LIMIT = 40
