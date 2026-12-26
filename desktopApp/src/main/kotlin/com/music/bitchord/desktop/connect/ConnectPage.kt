package com.music.bitchord.desktop.connect

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DataUsage
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.music.bitchord.desktop.DesktopAccent
import com.music.bitchord.desktop.DesktopAddonSource
import com.music.bitchord.desktop.DesktopAudioQuality
import com.music.bitchord.desktop.DesktopDetectedFormat
import com.music.bitchord.desktop.DesktopExternalLinks
import com.music.bitchord.desktop.DesktopSecondary
import com.music.bitchord.desktop.DesktopSourceConfig
import com.music.bitchord.desktop.DesktopSourceFormats
import com.music.bitchord.desktop.DesktopSourceKind
import com.music.bitchord.desktop.DesktopSourceRegistry
import com.music.bitchord.desktop.DesktopStrings
import com.music.bitchord.desktop.PlaybackDiagnosticsExport
import com.music.bitchord.desktop.SettingsGroup
import com.music.bitchord.desktop.SettingsNavigationRow
import com.music.bitchord.desktop.SettingsToggle
import com.music.bitchord.desktop.desktopPopIn
import com.music.bitchord.desktop.desktopRowClickable
import com.music.bitchord.desktop.duplicateOf
import com.music.bitchord.desktop.inSourceOrder
import com.music.bitchord.desktop.refined.BrioConfirm
import com.music.bitchord.desktop.refined.BrioDropdown
import com.music.bitchord.desktop.refined.BrioIconButton
import com.music.bitchord.desktop.refined.BrioMenu
import com.music.bitchord.desktop.refined.BrioMenuEntry
import com.music.bitchord.desktop.refined.BrioMotion
import com.music.bitchord.desktop.refined.BrioSwitch
import com.music.bitchord.desktop.refined.DesktopAlert
import com.music.bitchord.desktop.refined.DialogAction
import com.music.bitchord.desktop.refined.brioChoices
import com.music.bitchord.desktop.refined.brioSpec
import com.music.bitchord.desktop.settingsRowVisible
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.UUID

/** What the page may do to the listener's list. */
internal class SourceActions(
    val enable: (DesktopSourceConfig, Boolean) -> Unit,
    val save: (DesktopSourceConfig) -> Unit,
    val remove: (DesktopSourceConfig) -> Unit,
    val move: (DesktopSourceConfig, Int) -> Unit,
)

/** Connection tests outlive the page that started them, so no row is left saying "Checking". */
internal object ConnectionTests {
    private const val AT_ONCE = 3
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val gate = Semaphore(AT_ONCE)

    fun run(sources: List<DesktopSourceConfig>) = sources
        .filter { it.isComplete && DesktopSourceRegistry.provider(it) != null }
        .forEach { scope.launch { gate.withPermit { DesktopSourceRegistry.test(it) } } }
}

private fun List<DesktopSourceConfig>.shown() = inSourceOrder().filter { it.kind != DesktopSourceKind.JAMENDO || JamendoProvider.allowed }

/** Every source in three groups. The numbers run through all of them: they are the order of preference. */
@Composable
internal fun ConnectSources(configs: List<DesktopSourceConfig>, quality: DesktopAudioQuality, actions: SourceActions) {
    var editing by remember { mutableStateOf<DesktopSourceConfig?>(null) }
    var removing by remember { mutableStateOf<DesktopSourceConfig?>(null) }
    val all = configs.shown()
    val movable = all.filter { it.isUserAdded }.map { it.id }

    // Only the ones nothing is known about: opening Settings is no reason to ask everyone again.
    LaunchedEffect(all.map { it.id to it.enabled }) {
        ConnectionTests.run(all.filter { it.isUserAdded && it.enabled && SourceHealthBook.of(it.id).state == SourceState.UNCHECKED })
    }

    @Composable
    fun Rows(kinds: (DesktopSourceKind) -> Boolean, heading: String) = all.forEachIndexed { index, config ->
        if (!kinds(config.kind) || !settingsRowVisible(heading, config.displayName)) return@forEachIndexed
        val at = movable.indexOf(config.id)
        SourceRow(
            index + 1, config, quality,
            onEdit = { editing = config }.takeIf { config.isUserAdded && !config.kind.retired },
            onToggle = { on: Boolean -> actions.enable(config, on) }.takeIf { config.kind != DesktopSourceKind.YOUTUBE && !config.kind.retired },
            onUp = { actions.move(config, -1) }.takeIf { at > 0 },
            onDown = { actions.move(config, 1) }.takeIf { at in 0 until movable.lastIndex },
            onRemove = { removing = config }.takeIf { config.isUserAdded },
        )
    }

    val builtIn = words("built_in", "Built-in sources")
    SettingsGroup(builtIn, Icons.Rounded.Hub) { Rows({ it == DesktopSourceKind.JIOSAAVN || it == DesktopSourceKind.YOUTUBE }, builtIn) }
    val addons = words("addons", "Custom add-ons")
    SettingsGroup(addons, Icons.Rounded.Extension) {
        Rows({ it == DesktopSourceKind.ADDON || it.retired }, addons)
        SettingsNavigationRow(words("add_addon", "Add an add-on"), words("add_addon_detail", "A server you run or were given a link to. Brio only asks it questions over the web and never runs code from it")) {
            editing = DesktopSourceConfig(id = UUID.randomUUID().toString(), kind = DesktopSourceKind.ADDON)
        }
    }
    val personal = words("personal", "Personal music sources")
    SettingsGroup(personal, Icons.Rounded.Dns) {
        Rows({ it.personal }, personal)
        SettingsNavigationRow(words("add_navidrome", "Connect a Navidrome server"), words("add_navidrome_detail", "Optional. For music you keep on a server of your own; also works with others that speak OpenSubsonic")) {
            editing = DesktopSourceConfig(id = UUID.randomUUID().toString(), kind = DesktopSourceKind.NAVIDROME)
        }
        if (JamendoProvider.allowed && all.none { it.kind == DesktopSourceKind.JAMENDO }) {
            SettingsNavigationRow(words("add_jamendo", "Connect Jamendo (experimental)"), words("add_jamendo_detail", "Independent artists under open licences. Not a catalogue of well-known music")) {
                editing = DesktopSourceConfig(id = "jamendo", kind = DesktopSourceKind.JAMENDO, enabled = false, allowDownloads = false)
            }
        }
    }

    editing?.let { config ->
        val isNew = configs.none { it.id == config.id }
        val save = { saved: DesktopSourceConfig -> actions.save(saved); editing = null }
        if (config.kind.personal) PersonalEditor(config, configs, isNew, { editing = null }, save)
        else AddonEditor(config, configs, isNew, { editing = null }, save)
    }
    removing?.let { config ->
        BrioConfirm(
            words("remove_title", "Remove this source?"),
            config.displayName + ". " + words("remove_detail", "Brio forgets its address and sign-in. Your songs, playlists and downloads stay."),
            DesktopStrings["remove", "Remove"], { actions.remove(config) }, { removing = null },
        )
    }
}

@Composable
private fun SourceRow(
    position: Int,
    config: DesktopSourceConfig,
    quality: DesktopAudioQuality,
    onEdit: (() -> Unit)?,
    onToggle: ((Boolean) -> Unit)?,
    onUp: (() -> Unit)?,
    onDown: (() -> Unit)?,
    onRemove: (() -> Unit)?,
) {
    val known by SourceHealthBook.all.collectAsState()
    val health = known[config.id] ?: SourceHealthBook.of(config.id)
    var open by remember(config.id) { mutableStateOf(false) }
    var menu by remember(config.id) { mutableStateOf(false) }
    val skipped = config.enabled && !quality.permits(config.kind)
    val used = config.enabled && !config.kind.retired
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().desktopRowClickable { open = !open }.padding(vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val dim = Modifier.alpha(if (used) 1f else 0.5f)
            Text("$position", Modifier.width(24.dp).then(dim), color = DesktopSecondary)
            Icon(config.kind.icon, null, dim.size(21.dp), tint = DesktopAccent)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(config.displayName, dim, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val mark = when {
                        !used || skipped || !config.isComplete -> null
                        health.state.trouble -> Icons.Rounded.ErrorOutline
                        health.state == SourceState.CONNECTED || health.state == SourceState.NO_MATCH -> Icons.Rounded.CheckCircle
                        else -> null
                    }
                    if (mark != null) Icon(mark, null, Modifier.padding(end = 5.dp).size(14.dp), tint = if (health.state.trouble) DesktopAccent else DesktopSecondary)
                    Text(
                        when {
                            config.kind.retired -> words("retired", "No longer used")
                            !config.isComplete -> words("incomplete", "Setup required")
                            !config.enabled -> DesktopStrings["d_off", "Off"]
                            // The quality chosen, not the switch, is why it is passed over.
                            skipped -> words("skipped", "Not asked at this audio quality")
                            else -> health.line()
                        },
                        color = DesktopSecondary, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Box {
                BrioIconButton(Icons.Rounded.MoreVert, words("options", "Options for") + " " + config.displayName, { menu = true })
                BrioMenu(menu, { menu = false }, buildList {
                    if (!config.kind.retired) add(BrioMenuEntry.Item(if (health.state.trouble) DesktopStrings["retry", "Retry"] else words("test", "Test connection"), enabled = config.isComplete) { ConnectionTests.run(listOf(config)) })
                    onEdit?.let { add(BrioMenuEntry.Item(words("edit", "Edit or rename"), onClick = it)) }
                    onUp?.let { add(BrioMenuEntry.Item(words("up", "Move up"), onClick = it)) }
                    onDown?.let { add(BrioMenuEntry.Item(words("down", "Move down"), onClick = it)) }
                    onRemove?.let { add(BrioMenuEntry.Divider); add(BrioMenuEntry.Item(DesktopStrings["remove", "Remove"], destructive = true, onClick = it)) }
                }, alignEnd = true)
            }
            Spacer(Modifier.width(8.dp))
            when {
                config.kind.retired -> Unit
                onToggle == null -> Text(DesktopStrings["always_on", "Always on"], color = DesktopSecondary, style = MaterialTheme.typography.bodySmall)
                else -> BrioSwitch(config.enabled, onToggle)
            }
        }
        AnimatedVisibility(
            open || config.kind.retired,
            enter = fadeIn(brioSpec(BrioMotion.HOVER)) + expandVertically(brioSpec(BrioMotion.SELECTION)),
            exit = fadeOut(brioSpec(BrioMotion.HOVER, arriving = false)) + shrinkVertically(brioSpec(BrioMotion.SELECTION, arriving = false)),
        ) { SourceDetails(config, health) }
    }
}

@Composable
private fun SourceDetails(config: DesktopSourceConfig, health: SourceHealth) {
    Column(Modifier.padding(start = 57.dp, bottom = 12.dp), Arrangement.spacedBy(3.dp)) {
        if (config.kind.retired) return@Column Small(
            words("retired_detail", "This was a module source: program code that a server sent to your computer to run. Brio no longer runs code from any server. Your entry is kept as it was until you remove it. If its maker also offers an add-on address, add that instead."),
        )
        val provider = remember(config) { DesktopSourceRegistry.provider(config) } ?: return@Column
        Small(provider.abilities.joinToString(" · ") { it.label } + if (config.isUserAdded && !provider.mayDownload) " · " + DesktopStrings["source_downloads_off", "Streaming only"] else "")
        Small(words("last_ok", "Last answered") + ": " + (health.lastOkAt?.let(::moment) ?: words("never", "not since it was added")))
        if (health.state.advice.isNotEmpty()) Small(health.state.advice)
        if (config.baseUrl.startsWith("http://", ignoreCase = true)) Small(words("plain", "This address is not encrypted. That is fine inside your home, but not over the internet."))
        if (config.kind == DesktopSourceKind.JAMENDO) {
            val credit by JamendoProvider.credit.collectAsState()
            credit?.let { played ->
                Small(words("jamendo_played", "Last played from Jamendo") + ": ${played.title}, ${played.artist}")
                Row {
                    if (played.page.startsWith("http")) DialogAction(words("jamendo_page", "Open on Jamendo"), { DesktopExternalLinks.open(played.page) })
                    if (played.licence.startsWith("http")) DialogAction(words("jamendo_licence", "Licence"), { DesktopExternalLinks.open(played.licence) })
                }
            }
        }
    }
}

@Composable
private fun Small(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, color = DesktopSecondary, style = MaterialTheme.typography.bodySmall)

private val DesktopSourceKind.icon: ImageVector
    get() = when (this) {
        DesktopSourceKind.ADDON -> Icons.Rounded.Extension
        DesktopSourceKind.CUSTOM_MODULE, DesktopSourceKind.MODULE -> Icons.Rounded.RemoveCircleOutline
        DesktopSourceKind.JIOSAAVN -> Icons.Rounded.GraphicEq
        DesktopSourceKind.YOUTUBE -> Icons.Rounded.PlayCircle
        DesktopSourceKind.NAVIDROME -> Icons.Rounded.Dns
        DesktopSourceKind.JAMENDO -> Icons.Rounded.LibraryMusic
    }

private fun SourceHealth.line(): String = listOfNotNull(
    state.label,
    latencyMs?.takeIf { state == SourceState.CONNECTED || state == SourceState.NO_MATCH }?.let { "$it ms" },
    until?.takeIf { state == SourceState.LIMITED }?.let { words("until", "until") + " " + moment(it) },
).joinToString(" · ")

private fun moment(at: Long): String =
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).format(Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()))

/** The way here from Settings > Audio, where the sources used to be. */
@Composable
internal fun ConnectShortcut(configs: List<DesktopSourceConfig>, quality: DesktopAudioQuality, onOpen: () -> Unit) {
    val on = configs.shown().count { it.enabled && it.isComplete && !it.kind.retired }
    SettingsNavigationRow(words("shortcut", "Audio quality and sources"), "${quality.label} · $on " + words("shortcut_on", "sources on, in Brio Connect"), onOpen)
}

/** Under the quality choices: what the words do and do not promise. */
@Composable
internal fun QualityNote(quality: DesktopAudioQuality) = Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Small(quality.detail)
    if (quality.wantsLossless) Small(words("quality_note", "Before changing to a better copy, Brio opens it and checks its codec, bit depth and sample rate. That shows what the file is. It cannot show how the recording was made, or whether it was compressed once before."))
}

@Composable
internal fun DataUseSettings(quality: DesktopAudioQuality) {
    val upgrades by DataPreferences.upgrades.collectAsState()
    val pause by DataPreferences.pauseOnMetered.collectAsState()
    val limit by DataPreferences.meteredLimit.collectAsState()
    val metered by DesktopConnection.state.collectAsState()
    LaunchedEffect(Unit) { DesktopConnection.refresh() }
    SettingsGroup(words("data", "Data use"), Icons.Rounded.DataUsage) {
        SettingsToggle(
            words("upgrades", "Look for better copies"),
            words("upgrades_detail", "Keeps asking your sources while a song plays, and ahead for the next ones. Off uses less data: a song stays on the first copy found"),
            upgrades, DataPreferences::setUpgrades,
        )
        if (upgrades) SettingsToggle(
            words("pause", "Not on a metered connection"),
            words("pause_detail", "Stops looking for better copies while Windows counts your data"),
            pause, DataPreferences::setPauseOnMetered,
        )
        val title = words("limit", "Highest quality on a metered connection")
        val state = when (metered) {
            Metered.YES -> words("metered_yes", "Windows says this connection is metered")
            Metered.NO -> words("metered_no", "Windows says this connection is not metered")
            Metered.UNKNOWN -> words("metered_unknown", "Windows did not say whether this connection is metered, so these limits are not applied")
        }
        if (settingsRowVisible(title, state)) Row(Modifier.fillMaxWidth().padding(vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                Text(state, color = DesktopSecondary, style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.width(18.dp))
            val same = words("limit_same", "Same as usual")
            BrioDropdown(limit?.label ?: same, brioChoices(listOf(null) + DesktopAudioQuality.entries.filter { it != DesktopAudioQuality.LOSSLESS }.reversed(), limit, { it?.label ?: same }, DataPreferences::setMeteredLimit))
        }
        val estimate = words("estimate", "Estimated data for an hour of music")
        if (settingsRowVisible(estimate)) Column(Modifier.padding(vertical = 13.dp), Arrangement.spacedBy(3.dp)) {
            Text(estimate, style = MaterialTheme.typography.bodyLarge)
            DesktopAudioQuality.entries.reversed().forEach { rung ->
                val (low, high) = rung.usualKbps.let { DataPreferences.hourly(it.first) to DataPreferences.hourly(it.last) }
                Row(Modifier.alpha(if (rung == quality) 1f else 0.7f)) {
                    Small(rung.label, Modifier.width(150.dp))
                    Small(if (low == high) "$low MB" else "$low – $high MB")
                }
            }
            Small(words("estimate_note", "Worked out from usual bitrates, not measured. Lossless depends on the music."))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ConnectionDiagnostics(configs: List<DesktopSourceConfig>) {
    val known by SourceHealthBook.all.collectAsState()
    val scope = rememberCoroutineScope()
    var saved by remember { mutableStateOf<String?>(null) }
    val on = configs.shown().filter { it.enabled && !it.kind.retired }
    val title = words("diagnostics", "Connection diagnostics")
    SettingsGroup(title, Icons.Rounded.NetworkCheck) {
        if (settingsRowVisible(title)) Column(Modifier.fillMaxWidth().padding(vertical = 13.dp), Arrangement.spacedBy(8.dp)) {
            Text(words("order", "How a song finds its copy"), style = MaterialTheme.typography.bodyLarge)
            Small(words("order_detail", "All sources that are on are asked at once, and the song starts with the first good answer, so it starts quickly. When Brio can choose between copies, better verified quality wins; between equals, the source higher in the list. A source that fails is passed over and the next one is used. A copy that might be another recording is never used."))
            on.filter { known[it.id]?.state?.trouble == true }.forEach { config ->
                val state = known.getValue(config.id).state
                Small("${config.displayName}: ${state.label}. ${state.advice}")
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton({ ConnectionTests.run(on) }, enabled = on.none { known[it.id]?.state == SourceState.CHECKING }) { Text(words("test_all", "Test all that are on")) }
                OutlinedButton({
                    scope.launch {
                        val file = withContext(Dispatchers.IO) { ConnectionReport.export(configs.shown()) }
                        saved = file?.let { words("saved", "Saved to") + " $it" } ?: words("not_saved", "The report could not be saved")
                    }
                }) { Text(words("export", "Export connection report")) }
            }
            saved?.let { Small(it) }
            Small(words("export_detail", "The report holds names, states and times. Addresses, keys and account names are left out."))
            PlaybackDiagnosticsExport()
        }
    }
}

// ── Editors ──────────────────────────────────────────────────────────────

/** Stands in for a source while its address or sign-in is tried, so a mistake does not mark the real one. */
private const val TRYING = "trying"

@Composable
private fun EditorField(value: String, onChange: (String) -> Unit, label: String, hint: String = "", hidden: Boolean = false, secret: Boolean = false) {
    var shown by remember { mutableStateOf(!hidden) }
    OutlinedTextField(
        value, onChange, Modifier.fillMaxWidth(), label = { Text(label) }, placeholder = { Text(hint) }, singleLine = true,
        visualTransformation = if (shown) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = if (!hidden || secret) null else {
            {
                IconButton({ shown = !shown }) {
                    Icon(if (shown) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, if (shown) words("hide", "Hide") else words("show", "Show"), Modifier.size(19.dp))
                }
            }
        },
    )
}

@Composable
private fun AddonEditor(
    config: DesktopSourceConfig,
    configured: List<DesktopSourceConfig>,
    isNew: Boolean,
    onDismiss: () -> Unit,
    onSave: (DesktopSourceConfig) -> Unit,
) {
    var label by remember(config.id) { mutableStateOf(config.label) }
    var baseUrl by remember(config.id) { mutableStateOf(config.baseUrl) }
    var checking by remember(config.id) { mutableStateOf(false) }
    var message by remember(config.id) { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val candidate = config.copy(label = label.trim(), baseUrl = baseUrl.trim())

    /** Works out what is actually on the end of the URL before storing it. */
    fun identify(thenSave: Boolean) {
        if (candidate.baseUrl.isBlank() || checking) return
        // A new name needs no server.
        if (thenSave && !isNew && candidate.baseUrl == config.baseUrl) return onSave(candidate)
        checking = true
        message = null
        scope.launch {
            val outcome = DesktopSourceFormats.identify(candidate.baseUrl)
            outcome.fold(
                onSuccess = { detected ->
                    when (detected) {
                        is DesktopDetectedFormat.Addon -> {
                            val named = candidate.copy(
                                kind = DesktopSourceKind.ADDON,
                                baseUrl = detected.baseUrl,
                                label = candidate.label.ifBlank { detected.manifest.displayName },
                                allowDownloads = detected.manifest.downloadsAllowed,
                            )
                            val duplicate = configured.duplicateOf(named.baseUrl, exceptId = named.id)
                            when {
                                duplicate != null -> message = words("duplicate", "Already added as") + " ${duplicate.displayName}"
                                thenSave -> onSave(named)
                                else -> {
                                    val answer = DesktopSourceRegistry.test(named.copy(id = TRYING))
                                    val state = SourceHealthBook.of(TRYING)
                                    DesktopAddonSource.forget(TRYING)
                                    message = answer.fold({ "${detected.manifest.displayName} · ${state.line()}" }, { it.message ?: state.state.advice })
                                }
                            }
                        }
                        is DesktopDetectedFormat.ModuleIndex -> message =
                            words("module_refused", "This is a module index: program code for your computer to run. Brio does not run code from a server. Ask its maker for an add-on address.")
                        is DesktopDetectedFormat.Unsupported -> message = detected.reason
                    }
                },
                onFailure = { message = (it as? com.music.bitchord.desktop.DesktopAddonException)?.message ?: words("no_answer", "Nothing answered at that address") },
            )
            checking = false
        }
    }

    EditorFrame(if (isNew) words("add_addon", "Add an add-on") else config.displayName, checking, candidate.baseUrl.isNotBlank(), message, onDismiss, { identify(false) }, { identify(true) }) {
        // An add-on's address often holds its key, so one already saved is not put on show.
        EditorField(baseUrl, { baseUrl = it; message = null }, words("address", "Add-on address"), "https://example.com/addon", hidden = !isNew)
        EditorField(label, { label = it }, DesktopStrings["d_name_optional", "Name (optional)"], DesktopStrings["d_my_music_source", "My music source"])
        Small(words("addon_note", "Only add servers you trust to receive the names of the songs you play."))
    }
}

@Composable
private fun PersonalEditor(
    config: DesktopSourceConfig,
    configured: List<DesktopSourceConfig>,
    isNew: Boolean,
    onDismiss: () -> Unit,
    onSave: (DesktopSourceConfig) -> Unit,
) {
    val jamendo = config.kind == DesktopSourceKind.JAMENDO
    var label by remember(config.id) { mutableStateOf(config.label) }
    var address by remember(config.id) { mutableStateOf(config.baseUrl) }
    var user by remember(config.id) { mutableStateOf(config.user) }
    var typed by remember(config.id) { mutableStateOf("") }
    var checking by remember(config.id) { mutableStateOf(false) }
    var message by remember(config.id) { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val secret = when {
        // The old secret fits only the way of signing in it was made for.
        typed.isEmpty() -> config.secret.takeIf { user.isBlank() == config.user.isBlank() }.orEmpty()
        jamendo || user.isBlank() -> typed.trim()
        else -> remember(typed) { NavidromeProvider.seal(typed) }
    }
    val candidate = config.copy(label = label.trim(), baseUrl = if (jamendo) "" else NavidromeProvider.address(address), user = user.trim(), secret = secret)
    val ready = secret.isNotBlank() && (jamendo || candidate.baseUrl.startsWith("http://") || candidate.baseUrl.startsWith("https://"))

    fun check(thenSave: Boolean) {
        if (checking) return
        if (thenSave && !isNew && candidate.copy(label = config.label) == config) return onSave(candidate)
        val duplicate = configured.takeIf { !jamendo }?.duplicateOf(candidate.baseUrl, exceptId = config.id)
        if (duplicate != null) { message = words("duplicate", "Already added as") + " ${duplicate.displayName}"; return }
        checking = true
        message = null
        scope.launch {
            val answer = DesktopSourceRegistry.test(candidate.copy(id = TRYING))
            val state = SourceHealthBook.of(TRYING)
            val saves = answer.isSuccess && thenSave && !jamendo && NavidromeProvider(candidate.copy(id = TRYING)).letsSave()
            SourceHealthBook.forget(TRYING)
            checking = false
            answer.fold(
                { name -> if (thenSave) onSave(candidate.copy(allowDownloads = saves)) else message = "$name · ${state.line()}" },
                { message = it.message ?: state.state.advice },
            )
        }
    }

    val title = when {
        !isNew -> config.displayName
        jamendo -> words("add_jamendo", "Connect Jamendo (experimental)")
        else -> words("add_navidrome", "Connect a Navidrome server")
    }
    EditorFrame(title, checking, ready, message, onDismiss, { check(false) }, { check(true) }) {
        val kept = if (config.secret.isNotBlank()) words("kept", "Saved. Type to replace it") else ""
        if (jamendo) {
            EditorField(typed, { typed = it; message = null }, words("client_id", "Client ID"), kept, hidden = true)
            Small(words("jamendo_note", "The Client ID comes from your own free account on devportal.jamendo.com. Brio never needs the Client Secret, so do not enter that. Songs are streamed only, never saved."))
        } else {
            EditorField(address, { address = it; message = null }, words("server_address", "Server address"), "https://music.example.com")
            EditorField(user, { user = it; message = null }, words("user", "Username (leave empty to use an API key)"))
            EditorField(typed, { typed = it; message = null }, if (user.isBlank()) words("api_key", "API key") else words("password", "Password"), kept, hidden = true, secret = true)
            Small(if (user.isBlank()) words("key_note", "The key is sealed by Windows for your account.") else words("navidrome_note", "The password itself is not kept: Brio stores a scrambled form that the server accepts, sealed by Windows for your account."))
            if (address.trim().startsWith("http://", ignoreCase = true)) Small(words("plain", "This address is not encrypted. That is fine inside your home, but not over the internet."))
        }
        EditorField(label, { label = it }, DesktopStrings["d_name_optional", "Name (optional)"], config.kind.label)
    }
}

@Composable
private fun EditorFrame(
    title: String,
    checking: Boolean,
    ready: Boolean,
    message: String?,
    onDismiss: () -> Unit,
    onTest: () -> Unit,
    onSave: () -> Unit,
    fields: @Composable () -> Unit,
) = DesktopAlert(
    modifier = Modifier.desktopPopIn(),
    onDismissRequest = onDismiss,
    title = { Text(title) },
    text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            fields()
            message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
    },
    dismissButton = { DialogAction(DesktopStrings["cancel", "Cancel"], onDismiss) },
    confirmButton = {
        Row {
            DialogAction(if (checking) SourceState.CHECKING.label else words("test_short", "Test"), onTest, enabled = ready && !checking)
            DialogAction(DesktopStrings["save", "Save"], onSave, ready && !checking, primary = true)
        }
    },
)
