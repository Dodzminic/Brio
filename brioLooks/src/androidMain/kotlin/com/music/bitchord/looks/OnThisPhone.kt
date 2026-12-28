package com.music.bitchord.looks

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.PowerManager
import android.provider.OpenableColumns
import android.view.Window
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.music.bitchord.desktop.Android
import com.music.bitchord.desktop.atmosphere.LyricFaces
import com.music.bitchord.desktop.smallCover
import java.io.File
import kotlin.math.max
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// What Brio Studio and the stage ask of the phone they are on, answered for Android. The iPhone's answers have the same names.

/**
 * Once, before the first screen. [saved] is the app's own settings file, so a backup carries the looks along;
 * [outputTaken] says when the output belongs to the music alone, and a machine's noises stay silent.
 */
fun BrioLooks.start(context: Context, saved: SharedPreferences, host: BrioHost, outputTaken: () -> Boolean) {
    val app = context.applicationContext
    Android.app = app
    Android.saved = saved
    Android.outputTaken = outputTaken
    LyricFaces.assets = app.assets
    val power = app.getSystemService(PowerManager::class.java)
    begin(host, power?.isPowerSaveMode == true)
    // Sent by the system alone.
    app.registerReceiver(object : BroadcastReceiver() { override fun onReceive(context: Context, intent: Intent) = lowPower(power?.isPowerSaveMode == true) }, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED))
}

private tailrec fun Context.activity(): Activity? = when (this) { is Activity -> this; is ContextWrapper -> baseContext.activity(); else -> null }

/** A phone, on which a machine lies down; not a tablet. */
@Composable
internal fun narrowScreen(): Boolean = LocalContext.current.resources.configuration.smallestScreenWidthDp < 600

/** The system's bars step aside and the screen stays on, for as long as this is shown. */
@Composable
internal fun WholeScreen() {
    val view = LocalView.current
    val window: Window? = (view.parent as? DialogWindowProvider)?.window ?: view.context.activity()?.window
    DisposableEffect(window) {
        val bars = window?.let { WindowCompat.getInsetsController(it, view) }
        bars?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars?.hide(WindowInsetsCompat.Type.systemBars())
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            bars?.show(WindowInsetsCompat.Type.systemBars())
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }
}

@Composable
internal fun Lying() {
    val activity = LocalContext.current.activity() ?: return
    DisposableEffect(activity) {
        val before = activity.requestedOrientation
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        onDispose { activity.requestedOrientation = before }
    }
}

/** Opens the system's own picture picker; [onKept] gets the path of Brio's small copy. */
@Composable
internal fun pictureChoice(onKept: (String) -> Unit): () -> Unit {
    val scope = rememberCoroutineScope()
    val told by rememberUpdatedState(onKept)
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) scope.launch {
            keepPicture(uri)?.let { told(it) }
            withContext(Dispatchers.IO) { tidyPictures() }
        }
    }
    return { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
}

/** Keeps a small, softened copy of the picture that was chosen, and names it; null when it is none. */
private suspend fun keepPicture(uri: Uri): String? = withContext(Dispatchers.IO) {
    // Read by the same loader as every cover, which knows which way up a photograph is.
    val read = smallCover(uri.toString(), BACKDROP_PX)?.asAndroidBitmap() ?: return@withContext null
    runCatching {
        val scale = BACKDROP_PX.toFloat() / max(read.width, read.height)
        val small = Bitmap.createScaledBitmap(read, (read.width * scale).toInt().coerceAtLeast(1), (read.height * scale).toInt().coerceAtLeast(1), true)
        val file = File(File(Android.app.filesDir, "brio_backdrop").apply { mkdirs() }, "${System.currentTimeMillis()}.png")
        file.outputStream().use { small.compress(Bitmap.CompressFormat.PNG, 100, it) }
        file.path
    }.getOrNull()
}

/** Copies no look stands on any more go. */
private fun tidyPictures() {
    val used = picturesInUse()
    File(Android.app.filesDir, "brio_backdrop").listFiles()?.forEach { if (it.path !in used) it.delete() }
}

internal suspend fun storedPicture(path: String): ImageBitmap? = withContext(Dispatchers.IO) { runCatching { BitmapFactory.decodeFile(path)?.asImageBitmap() }.getOrNull() }

/** Opens the system's file picker for a text; [onRead] gets its name and words, or null when it could not be read or is larger than [most] bytes. */
@Composable
internal fun textFileChoice(most: Int, onRead: (String, String?) -> Unit): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val told by rememberUpdatedState(onRead)
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val (name, words) = withContext(Dispatchers.IO) {
                val name = runCatching { context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } }.getOrNull()
                name.orEmpty() to runCatching {
                    context.contentResolver.openInputStream(uri)!!.use { input ->
                        val buffer = ByteArray(most + 1)
                        var size = 0
                        while (size < buffer.size) { val got = input.read(buffer, size, buffer.size - size); if (got < 0) break; size += got }
                        require(size <= most) { "too big" }
                        String(buffer, 0, size)
                    }
                }.getOrNull()
            }
            told(name, words)
        }
    }
    return { pick.launch(arrayOf("text/*", "application/octet-stream")) }
}

/** Asks where to save a text, by name and words. */
@Composable
internal fun textFileSaver(onDone: (Boolean) -> Unit): (String, String) -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val told by rememberUpdatedState(onDone)
    val words = remember { mutableStateOf("") }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) scope.launch { told(withContext(Dispatchers.IO) { runCatching { context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(words.value.toByteArray()) } }.isSuccess }) }
    }
    return { name, text -> words.value = text; pick.launch(name) }
}
