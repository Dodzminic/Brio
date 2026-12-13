package com.music.bitchord.desktop

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DesktopUpdateCheckerTest {
    private fun releases(vararg entries: String) =
        Json.parseToJsonElement("[" + entries.joinToString(",") + "]") as JsonArray

    private fun release(tag: String, asset: String?, prerelease: Boolean = true, draft: Boolean = false) = """
        {"tag_name":"$tag","html_url":"https://github.com/x/$tag","draft":$draft,"prerelease":$prerelease,
         "assets":[${asset?.let { """{"name":"$it","state":"uploaded","browser_download_url":"https://dl/$it"}""" } ?: ""}]}
    """

    @Test
    fun offersTheNewestBetaWithAnInstaller() {
        val info = DesktopUpdateChecker.newestInstallable(
            releases(
                release("v1.21.35", "ReChord-1.21.35.exe"),
                release("v1.21.36", null),
                release("v1.21.37", "ReChord-1.21.37.exe", draft = true),
            ),
            current = "1.21.34",
        )!!
        assertEquals("1.21.35", info.version)
        assertEquals("https://dl/ReChord-1.21.35.exe", info.downloadUrl)
    }

    @Test
    fun saysNothingWhenAlreadyUpToDate() {
        assertNull(DesktopUpdateChecker.newestInstallable(releases(release("v1.21.34", "ReChord-1.21.34.exe")), "1.21.34"))
        assertNull(DesktopUpdateChecker.newestInstallable(releases(), "1.21.34"))
    }
}
