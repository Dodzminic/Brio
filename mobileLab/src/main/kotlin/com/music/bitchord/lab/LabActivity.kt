package com.music.bitchord.lab

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.PowerManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.music.bitchord.desktop.atmosphere.LyricFaces

/** What a test asks for from outside, so every picture and every measurement can be made again the same way. */
internal class LabOrder(val page: String?, val preset: String?, val effect: String?, val song: Int, val at: Long, val fps: Int, val calm: Boolean, val meter: Boolean)

class LabActivity : ComponentActivity() {
    private var order by mutableStateOf(LabOrder(null, null, null, 0, -1, 0, false, false))
    private lateinit var meter: LabMeter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        LyricFaces.assets = assets
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        meter = LabMeter(window, getSystemService(PowerManager::class.java))
        order = read(intent)
        setContent { LabApp(order, meter) }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); order = read(intent) }
    override fun onStart() { super.onStart(); meter.start(); meter.clear() }
    override fun onStop() { meter.stop(); super.onStop() }

    private fun read(from: Intent) = LabOrder(
        from.getStringExtra("page"), from.getStringExtra("preset"), from.getStringExtra("effect"), from.getIntExtra("song", 0),
        from.getIntExtra("at", -1).toLong(), from.getIntExtra("fps", 0), from.getBooleanExtra("calm", false), from.getBooleanExtra("meter", false),
    )
}
