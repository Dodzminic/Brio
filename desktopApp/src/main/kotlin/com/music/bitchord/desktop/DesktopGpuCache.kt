package com.music.bitchord.desktop

import java.awt.Component
import java.awt.Container
import java.awt.Window

/**
 * Holds Skia's texture cache to [LIMIT_BYTES] instead of its default 256 MB.
 *
 * Every picture drawn is uploaded as a texture and kept until the cache is full. A playing video
 * uploads a new one per frame, so the cache filled with frames nobody would draw again, and on a
 * PC whose graphics share main memory that was a quarter of a gigabyte of Brio's RAM. Measured
 * with a music video in the full player: 1,337 MB with the default, 951 MB at 64 MB.
 *
 * Compose offers no setting for this, so the window's Skia context is reached by name.
 * shortcut: reflection into Skiko internals; if an update renames them this logs and does nothing,
 * and the default comes back. Replace with a public API if Compose ever adds one.
 */
internal object DesktopGpuCache {

    private const val LIMIT_BYTES = 64L * 1024 * 1024

    /** True once the limit is in place; false while the context does not exist yet. */
    fun limit(window: Window): Boolean = runCatching {
        val layer = skiaLayerIn(window) ?: return false
        val redrawer = field(field(layer, "redrawerManager") ?: return false, "redrawer") ?: return false
        val context = field(field(redrawer, "contextHandler") ?: return false, "context") ?: return false
        context.javaClass.getMethod("setResourceCacheLimit", Long::class.javaPrimitiveType).invoke(context, LIMIT_BYTES)
        DesktopTrackLog.log("graphics: texture cache held to ${LIMIT_BYTES / 1024 / 1024} MB")
        true
    }.getOrElse {
        DesktopTrackLog.log("graphics: could not limit the texture cache (${it.javaClass.simpleName}); keeping Skia's default")
        true
    }

    private fun skiaLayerIn(component: Component): Component? {
        var type: Class<*>? = component.javaClass
        while (type != null) {
            if (type.name == "org.jetbrains.skiko.SkiaLayer") return component
            type = type.superclass
        }
        return (component as? Container)?.components?.firstNotNullOfOrNull(::skiaLayerIn)
    }

    private fun field(owner: Any, name: String): Any? {
        var type: Class<*>? = owner.javaClass
        while (type != null) {
            type.declaredFields.firstOrNull { it.name == name }?.let { found ->
                found.isAccessible = true
                return found.get(owner)
            }
            type = type.superclass
        }
        return null
    }
}
