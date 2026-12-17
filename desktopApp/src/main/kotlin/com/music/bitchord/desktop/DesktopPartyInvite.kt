package com.music.bitchord.desktop

import com.music.bitchord.data.listentogether.JamInvite
import java.net.URI
import java.net.URLDecoder

/** An invite can select a known server, never silently add a new one. */
internal data class DesktopPartyInvite(val code: String, val server: String? = null) {
    companion object {
        private val codePattern = Regex("[A-Za-z0-9]{6}")

        fun parse(raw: String, default: String, custom: String): DesktopPartyInvite? {
            val text = raw.trim()
            if (codePattern.matches(text)) return DesktopPartyInvite(text.uppercase())
            val uri = runCatching { URI(text) }.getOrNull() ?: return null
            if (uri.scheme == null || uri.userInfo != null || uri.host == null) return null
            val params = uri.rawQuery.orEmpty().split('&').map { it.split('=', limit = 2) }
            if (params.count { it.first().equals("server", true) } > 1) return null
            fun param(name: String) = params.firstOrNull { it.first().equals(name, true) }
                ?.let { URLDecoder.decode(it.getOrNull(1).orEmpty(), Charsets.UTF_8) }
            val explicit = param("server")
            val base: String?
            val code: String
            if (uri.scheme.lowercase() in setOf("bitchord", "rechord") && uri.rawAuthority.equals("party", true)) {
                code = uri.rawPath.trim('/').ifBlank { param("code").orEmpty() }
                base = explicit
            } else {
                val path = uri.rawPath
                if (!path.contains("/invite/")) return null
                code = path.substringAfterLast("/invite/")
                val origin = "${uri.scheme}://${uri.rawAuthority}" + path.substringBeforeLast("/invite/")
                if (origin.equals(JamInvite.ORIGIN, true)) {
                    base = explicit ?: default
                } else {
                    if (explicit != null) return null
                    base = origin
                }
            }
            if (!codePattern.matches(code)) return null
            val server = base?.let { DesktopListenTogether.normalizeServerUrl(it).getOrNull() ?: return null }
            if (server != null && (server.isBlank() || server != default && server != custom)) return null
            return DesktopPartyInvite(code.uppercase(), server)
        }
    }
}
