package com.music.bitchord.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DesktopBrowserCookiesTest {
    @Test
    fun `recognises a YouTube signing cookie`() {
        assertTrue(DesktopBrowserCookies.hasSigningSecret("SID=x; __Secure-3PAPISID=secret; other=y"))
    }

    @Test
    fun `reads Chromium profile display names from Local State`() {
        val state = """
            {
              "profile": {
                "info_cache": {
                  "Default": { "name": "Kushagra" },
                  "Profile 26": { "name": "Music account" }
                }
              }
            }
        """.trimIndent()

        assertEquals(
            mapOf("Default" to "Kushagra", "Profile 26" to "Music account"),
            DesktopBrowserCookies.chromiumProfileNames(state),
        )
    }

    @Test
    fun `never offers a Chrome-family browser on Windows`() {
        // Reading those means unwrapping the browser's own key, which is what antivirus flags.
        if (!DesktopPlatform.isWindows) return
        assertTrue(DesktopBrowserCookies.profiles().none { it.family == DesktopBrowserCookies.Family.CHROMIUM })
    }
}
