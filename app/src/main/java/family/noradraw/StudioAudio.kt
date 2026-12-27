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

/**
 * Picks the looping background track for a coloring page's category.
 * The dreamy synth-pop default track ([R.raw.coloring_music]) plays for Fantasy, on the book/library screens,
 * and for anything else (Family pages, imported photos, unknown or custom categories).
 * Category names are matched loosely: case, surrounding spaces, and spaces/hyphens/underscores are ignored,
 * and singular or plural both work.
 */
internal fun trackResForTheme(theme: String?): Int {
    val key = theme?.lowercase()?.filter { it.isLetterOrDigit() } ?: return R.raw.coloring_music
    return when (key) {
        "dragon", "dragons" -> R.raw.music_dragons
        "hero", "heroes", "pophero", "popheroes" -> R.raw.music_pop_heroes
        "animal", "animals" -> R.raw.music_animals
        "holiday", "holidays" -> R.raw.music_holidays
        "ocean", "oceans" -> R.raw.music_oceans
        "space" -> R.raw.music_space
        else -> R.raw.coloring_music
    }
}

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
    private var trackRes = R.raw.coloring_music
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

    /**
     * Switches the background music to the track for [theme] (null = book/library screen).
     * If that category uses the track that is already loaded, playback continues without restarting.
     * Otherwise the old player is released and the new loop starts only if music would be playing anyway.
     */
    fun setTheme(theme: String?) {
        val wanted = trackResForTheme(theme)
        if (wanted == trackRes) return
        trackRes = wanted
        music?.release()
        music = null
        update()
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
            music = MediaPlayer.create(context, trackRes, attributes, 0)?.apply {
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
