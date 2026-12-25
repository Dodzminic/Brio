package com.music.bitchord.desktop.metadata

import com.music.bitchord.desktop.DesktopPersistence

/** How much a repair may ask of the connection. */
internal enum class RepairNetwork(val label: String, val detail: String, val coverPx: Int) {
    CACHE_ONLY("Cache only", "Uses only what Brio already has on this computer. Nothing is sent or fetched", 0),
    DATA_SAVER("Data saver", "Saved artwork first, then only what is missing, in small sizes, each cover once", 600),
    FULL("Full quality", "Fetches larger artwork where there is any", 1200),
}

/** The choices under Settings > Downloads, which the studio starts from as well. */
internal class MetadataSettings(private val store: DesktopPersistence = DesktopPersistence()) {
    private inline fun <reified T : Enum<T>> choice(key: String, usual: T) = runCatching { enumValueOf<T>(store.string(key)) }.getOrDefault(usual)

    var embedTags: Boolean
        get() = store.boolean("metadata_embed_tags", true)
        set(value) = store.saveBoolean("metadata_embed_tags", value)
    var embedCover: Boolean
        get() = store.boolean("metadata_embed_cover", true)
        set(value) = store.saveBoolean("metadata_embed_cover", value)
    var profile: ArtworkProfile
        get() = choice("metadata_cover_profile", ArtworkProfile.COMPATIBLE)
        set(value) = store.saveString("metadata_cover_profile", value.name)
    var network: RepairNetwork
        get() = choice("metadata_network", RepairNetwork.DATA_SAVER)
        set(value) = store.saveString("metadata_network", value.name)
    init { ArtworkProfile.customPx = store.int("metadata_cover_px", 800); ArtworkProfile.customKb = store.int("metadata_cover_kb", 500) }

    fun customCover(px: Int, kb: Int) {
        ArtworkProfile.customPx = px; ArtworkProfile.customKb = kb
        store.saveInt("metadata_cover_px", px); store.saveInt("metadata_cover_kb", kb)
    }

    var filePattern: String
        get() = store.string("metadata_file_pattern").ifBlank { FilePattern.ALBUMS.text }
        set(value) = store.saveString("metadata_file_pattern", value)
    /** On, a repair only fills in what is missing or broken. */
    var preserve: Boolean
        get() = store.boolean("metadata_preserve", true)
        set(value) = store.saveBoolean("metadata_preserve", value)
    var folderArt: Boolean
        get() = store.boolean("metadata_folder_art", false)
        set(value) = store.saveBoolean("metadata_folder_art", value)
}
