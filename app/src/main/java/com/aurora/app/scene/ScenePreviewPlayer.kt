package com.aurora.app.scene

import android.content.Context
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import com.aurora.app.R
import com.aurora.app.lighting.BledomController

class ScenePreviewPlayer(context: Context) {
    private val appContext = context.applicationContext
    private val handler = Handler(Looper.getMainLooper())
    private val players = mutableListOf<MediaPlayer>()
    private var rampStep = 0
    private var targetBrightness = 70
    private var controller: BledomController? = null

    private val ledRamp = object : Runnable {
        override fun run() {
            val value = (targetBrightness * rampStep / RAMP_STEPS).coerceIn(1, targetBrightness)
            controller?.setBrightness(value)
            if (rampStep < RAMP_STEPS) {
                rampStep++
                handler.postDelayed(this, RAMP_INTERVAL_MS)
            }
        }
    }

    private data class SceneSound(val primary: Int, val secondary: Int, val rgb: Triple<Int, Int, Int>)

    private val soundscapes = listOf(
        // Couleurs dominantes choisies pour chaque paysage : océan, forêt,
        // cimes enneigées, jardin, aurores boréales et pluie.
        SceneSound(R.raw.ocean, 0, Triple(20, 115, 220)),
        SceneSound(R.raw.forest, R.raw.wind, Triple(35, 155, 65)),
        SceneSound(R.raw.wind, 0, Triple(125, 190, 235)),
        SceneSound(R.raw.river, R.raw.night, Triple(135, 165, 105)),
        SceneSound(R.raw.night, R.raw.wind, Triple(0, 205, 165)),
        SceneSound(R.raw.rain, R.raw.wind, Triple(75, 95, 175))
    )

    fun start(sceneIndex: Int, ledController: BledomController, brightness: Float, onStatus: (String) -> Unit) {
        stopAudio()
        handler.removeCallbacks(ledRamp)
        controller = ledController
        val scene = soundscapes[sceneIndex.coerceIn(soundscapes.indices)]
        playLoop(scene.primary, 0.72f)
        if (scene.secondary != 0) playLoop(scene.secondary, 0.38f)

        targetBrightness = (brightness.coerceIn(0.05f, 1f) * 100).toInt().coerceAtLeast(5)
        if (ledController.isConnected()) {
            ledController.setPower(true)
            ledController.setColor(scene.rgb.first, scene.rgb.second, scene.rgb.third)
            rampStep = 0
            handler.post(ledRamp)
            onStatus("Ambiance sonore et lumière progressive activées.")
        } else {
            onStatus("Ambiance sonore lancée. Connecte tes rubans dans l'onglet Lumière pour profiter aussi de l'éclairage progressif.")
        }
    }

    private fun playLoop(resourceId: Int, volume: Float) {
        val player = MediaPlayer.create(appContext, resourceId) ?: return
        player.isLooping = true
        player.setVolume(volume, volume)
        player.start()
        players.add(player)
    }

    fun stop() {
        handler.removeCallbacks(ledRamp)
        stopAudio()
        controller?.let { led ->
            if (led.isConnected()) led.setBrightness(targetBrightness)
        }
    }

    private fun stopAudio() {
        players.forEach { player ->
            runCatching { if (player.isPlaying) player.stop() }
            runCatching { player.release() }
        }
        players.clear()
    }

    fun release() {
        stop()
        controller = null
    }

    companion object {
        private const val RAMP_STEPS = 20
        private const val RAMP_INTERVAL_MS = 1_000L
    }
}
