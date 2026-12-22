package com.music.bitchord.desktop

import com.music.bitchord.desktop.refined.DialogAction
import com.music.bitchord.desktop.refined.DesktopAlert
import com.music.bitchord.ui.components.brioVerticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible

/**
 * "A new version is out": what changed, then Update now (download, close ReChord, start the
 * installer, so no file is in use while it updates), Later (asks again next launch) or Skip this
 * version (quiet until a newer one). Without an installer it can run, Update now opens the release
 * page instead.
 */
@Composable
internal fun DesktopUpdateDialog(
    update: DesktopUpdateChecker.UpdateInfo,
    onLater: () -> Unit,
    onSkip: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var job by remember { mutableStateOf<Job?>(null) }
    // Null while the size is unknown; the bar then runs without a position.
    var progress by remember { mutableStateOf<Float?>(0f) }
    var error by remember { mutableStateOf<String?>(null) }
    val downloading = job != null
    val canInstall = DesktopPlatform.isWindows &&
        update.downloadUrl?.let(DesktopUpdateChecker::isTrustedInstaller) == true

    fun updateNow() {
        if (!canInstall) {
            DesktopExternalLinks.open(update.downloadUrl ?: update.releaseUrl)
            onLater()
            return
        }
        error = null
        progress = 0f
        job = scope.launch {
            try {
                val file = runInterruptible(Dispatchers.IO) {
                    DesktopUpdateChecker.downloadInstaller(update.downloadUrl!!) { progress = it }
                }
                DesktopTrackLog.log("update: downloaded ${file.name}, starting it and quitting")
                DesktopUpdateChecker.launchInstaller(file)
                DesktopWindowVisibility.quit()
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                DesktopTrackLog.log("update: failed: ${failure.message}")
                error = "The update could not be downloaded: ${failure.message}. " +
                    "Try again, or get it from the release page."
            } finally {
                job = null
            }
        }
    }

    DesktopAlert(

        modifier = Modifier.desktopPopIn(),
        onDismissRequest = { if (!downloading) onLater() },
        properties = DialogProperties(dismissOnClickOutside = !downloading),
        title = { Text(DesktopStrings["d_update_available", "Update available"]) },
        text = {
            Column(Modifier.fillMaxWidth()) {
                Text(
                    "Brio ${update.version} is out. You have ${DesktopUpdateChecker.currentVersion}.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                val notes = update.notes?.let(DesktopUpdateChecker::readableNotes).orEmpty()
                if (notes.isNotBlank()) {
                    Spacer(Modifier.height(12.dp))
                    Text("What's new", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        notes,
                        color = DesktopSecondary,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.heightIn(max = 260.dp).brioVerticalScroll(),
                    )
                }
                if (downloading) {
                    Spacer(Modifier.height(16.dp))
                    val value = progress
                    if (value == null) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    } else {
                        LinearProgressIndicator(progress = { value }, modifier = Modifier.fillMaxWidth())
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Downloading" + (progress?.let { " ${(it * 100).toInt()}%" } ?: "…") +
                            " Brio will close and the installer will open.",
                        color = DesktopSecondary,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                error?.let {
                    Spacer(Modifier.height(12.dp))
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            if (downloading) {
                DialogAction(DesktopStrings["cancel", "Cancel"], { job?.cancel() })
            } else {
                DialogAction(if (canInstall) "Update now" else DesktopStrings["d_download", "Download"], ::updateNow, primary = true)
            }
        },
        dismissButton = {
            if (!downloading) {
                Row {
                    DialogAction("Skip this version", onSkip)
                    DialogAction(DesktopStrings["d_later", "Remind me later"], onLater)
                }
            }
        },
    )
}
