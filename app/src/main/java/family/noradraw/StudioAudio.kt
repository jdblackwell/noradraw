package family.noradraw

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.SoundPool
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

internal class StudioAudio(private val context: Context) {
    private val prefs = context.getSharedPreferences("studio_audio", Context.MODE_PRIVATE)
    var musicEnabled by mutableStateOf(prefs.getBoolean("music", true))
        private set
    var effectsEnabled by mutableStateOf(prefs.getBoolean("effects", true))
        private set
    private val manager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
    private var music: MediaPlayer? = null
    private var focused = false
    private var foreground = false
    private var focusRequest: AudioFocusRequest? = null
    private val pool = SoundPool.Builder().setMaxStreams(2).setAudioAttributes(attributes).build()
    private var ready = false
    private val tap: Int

    init {
        pool.setOnLoadCompleteListener { _, _, status -> ready = status == 0 }
        tap = pool.load(context, R.raw.crayon_tap, 1)
    }

    fun resume() {
        foreground = true
        update()
    }

    fun pause() {
        foreground = false
        abandonFocus()
    }

    fun setMusic(enabled: Boolean) {
        musicEnabled = enabled
        prefs.edit().putBoolean("music", enabled).apply()
        update()
    }

    fun setEffects(enabled: Boolean) {
        effectsEnabled = enabled
        prefs.edit().putBoolean("effects", enabled).apply()
        update()
        if (enabled) tick(1.22f)
    }

    private fun abandonFocus() {
        val request = focusRequest
        focusRequest = null
        focused = false
        music?.pause()
        pool.autoPause()
        if (request != null) manager.abandonAudioFocusRequest(request)
    }

    private fun update() {
        if (!foreground || !musicEnabled) {
            abandonFocus()
            return
        }
        if (focusRequest == null) {
            lateinit var request: AudioFocusRequest
            request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(attributes)
                .setWillPauseWhenDucked(true)
                .setOnAudioFocusChangeListener { change ->
                    if (focusRequest === request) {
                        focused = change == AudioManager.AUDIOFOCUS_GAIN
                        if (focused) playMusic() else {
                            music?.pause()
                            pool.autoPause()
                            if (change == AudioManager.AUDIOFOCUS_LOSS) abandonFocus()
                        }
                    }
                }.build()
            if (manager.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
                focusRequest = request
                focused = true
            }
        }
        if (focused) playMusic()
    }

    private fun playMusic() {
        if (music == null) {
            music = MediaPlayer.create(context, R.raw.coloring_music, attributes, 0)?.apply {
                isLooping = true
                setVolume(1f, 1f)
            }
        }
        music?.start()
    }

    fun tick(rate: Float) {
        if (ready && foreground && effectsEnabled && (!musicEnabled || focused)) {
            pool.play(tap, 0.8f, 0.8f, 1, 0, rate)
        }
    }

    fun release() {
        pause()
        music?.release()
        music = null
        pool.release()
    }
}
