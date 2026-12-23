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
    /** On, a repair only fills in what is missing or broken. */
    var preserve: Boolean
        get() = store.boolean("metadata_preserve", true)
        set(value) = store.saveBoolean("metadata_preserve", value)
    var folderArt: Boolean
        get() = store.boolean("metadata_folder_art", false)
        set(value) = store.saveBoolean("metadata_folder_art", value)
}
