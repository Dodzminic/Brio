package com.music.bitchord.ui.onboarding

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WelcomeStepTest {
    private fun walk(signedIn: Boolean) = generateSequence(WelcomeStep.WELCOME) { step -> step.next(signedIn).takeIf { it != step } }.toList()

    @Test fun `without an account every step is offered once`() = assertEquals(WelcomeStep.entries, walk(false))

    @Test fun `who is signed in is not asked to connect again`() =
        assertEquals(listOf(WelcomeStep.WELCOME, WelcomeStep.NAME, WelcomeStep.READY), walk(true))

    @Test fun `back walks the same way and ends at the welcome`() {
        for (signedIn in listOf(true, false)) walk(signedIn).zipWithNext { a, b -> assertEquals(a, b.before(signedIn)) }
        assertNull(WelcomeStep.WELCOME.before(false))
    }

    @Test fun `a failed page stays failed although it also reports to be finished`() =
        assertEquals(SignInAt.NO_PAGE, SignInAt.LOADING.pageFailed().pageShown())

    @Test fun `a network error does not hide the answer about the account`() {
        for (at in listOf(SignInAt.CHECKING, SignInAt.NO_PROFILE, SignInAt.NO_ACCOUNT)) { assertEquals(at, at.pageFailed()); assertEquals(at, at.pageShown()) }
    }
}
