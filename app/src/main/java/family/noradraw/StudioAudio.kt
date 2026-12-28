package family.noradraw

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.SoundPool
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.PI
import kotlin.math.cos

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

/**
 * Smooth ease curve for music fades: 0 at [progress] 0, 1 at progress 1, with gentle starts and ends.
 * Values outside 0..1 are clamped.
 */
internal fun fadeEase(progress: Float): Float {
    val p = progress.coerceIn(0f, 1f)
    return ((1.0 - cos(PI * p)) / 2.0).toFloat()
}

/** Volume during a fade-out that began at [from] (0..1), at [progress] through the fade. */
internal fun fadeOutVolume(from: Float, progress: Float): Float = (from * (1f - fadeEase(progress))).coerceIn(0f, 1f)

/** Volume during a fade-in that began at [from] (0..1) and ends at 1, at [progress] through the fade. */
internal fun fadeInVolume(from: Float, progress: Float): Float = (from + (1f - from) * fadeEase(progress)).coerceIn(0f, 1f)

internal class StudioAudio(private val context: Context) {
    private val prefs = context.getSharedPreferences("studio_audio", Context.MODE_PRIVATE)
    var musicEnabled by mutableStateOf(prefs.getBoolean("music", true))
        private set
    var effectsEnabled by mutableStateOf(prefs.getBoolean("effects", true))
        private set
    var muted by mutableStateOf(prefs.getBoolean("muted", false))
        private set
    /** True when music or effects can be heard. The book and coloring speakers use this for Sound On vs Sound Off. */
    val soundOn get() = !muted && (musicEnabled || effectsEnabled)
    private val manager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
    private var music: MediaPlayer? = null
    /** Raw resource of the track the current [music] player was created for (0 when there is no player). */
    private var loadedRes = 0
    /** Raw resource of the track that should be playing. */
    private var trackRes = R.raw.coloring_music
    private var volume = 1f
    private var focused = false
    private var foreground = false
    private var focusRequest: AudioFocusRequest? = null
    private val pool = SoundPool.Builder().setMaxStreams(2).setAudioAttributes(attributes).build()
    private var ready = false
    private val tap: Int

    // Fade transitions between tracks: fade the old track out, swap, then fade the new one in.
    private enum class Fade { NONE, OUT, IN }
    private val handler = Handler(Looper.getMainLooper())
    private var fade = Fade.NONE
    private var fadeFrom = 1f
    private var fadeStartedAt = 0L
    private var fadeDuration = 1L
    /** Set when a track change happened while music wasn't playing, so the next start fades in. */
    private var fadeInOnStart = false
    private var released = false
    private val fadeStep = object : Runnable {
        override fun run() { onFadeStep() }
    }

    init {
        pool.setOnLoadCompleteListener { _, _, status -> ready = status == 0 }
        tap = pool.load(context, R.raw.crayon_tap, 1)
    }

    fun resume() {
        if (released) return
        foreground = true
        update()
    }

    fun pause() {
        foreground = false
        stopFadesForInterruption()
        abandonFocus()
    }

    fun setMusic(enabled: Boolean) {
        musicEnabled = enabled
        prefs.edit().putBoolean("music", enabled).apply()
        if (enabled) applyMuted(false) else stopFadesForInterruption()
        update()
    }

    fun setEffects(enabled: Boolean) {
        effectsEnabled = enabled
        prefs.edit().putBoolean("effects", enabled).apply()
        if (enabled) applyMuted(false)
        update()
        if (enabled) tick(1.22f)
    }

    fun applyMuted(enabled: Boolean) {
        if (muted == enabled) return
        muted = enabled
        prefs.edit().putBoolean("muted", enabled).apply()
        if (enabled) stopFadesForInterruption()
        update()
    }

    /** Tap on the book or coloring speaker: silence everything, or restore sound. */
    fun toggleMute() {
        if (soundOn) applyMuted(true)
        else {
            if (!musicEnabled && !effectsEnabled) {
                musicEnabled = true
                effectsEnabled = true
                prefs.edit().putBoolean("music", true).putBoolean("effects", true).apply()
            }
            applyMuted(false)
            update()
        }
    }

    /**
     * Switches the background music to the track for [theme] (null = book/library screen).
     * If that category uses the track that is already loaded, playback continues without restarting.
     * While music is playing, a different track fades the current one out, then fades the new one in.
     * While music isn't playing, the track is swapped right away and fades in when playback next starts.
     */
    fun setTheme(theme: String?) {
        if (released) return
        val wanted = trackResForTheme(theme)
        val player = music
        if (!isAudible()) {
            // Not playing right now: swap immediately, no fade timer.
            cancelFade()
            trackRes = wanted
            if (player != null && loadedRes != wanted) {
                releasePlayer()
                fadeInOnStart = true
            } else if (player == null && fadeInOnStart && loadedRes != 0 && wanted == loadedRes) {
                // Switched away and back before playback restarted: the old track is still the right one.
                fadeInOnStart = false
            }
            if (foreground && musicEnabled) update()
            return
        }
        if (player == null) {
            trackRes = wanted
            update()
            return
        }
        if (wanted == loadedRes) {
            // Same track as the one loaded.
            trackRes = wanted
            if (fade == Fade.OUT) {
                // We were fading it out to switch away, but the user came back: fade it back up instead.
                startFade(Fade.IN, fadeInDuration(volume))
            }
            return
        }
        trackRes = wanted
        if (fade == Fade.OUT) return // Already fading out; it will load the latest trackRes when done.
        startFade(Fade.OUT, fadeOutDuration(volume))
    }

    private fun isAudible(): Boolean {
        val player = music ?: return false
        if (!foreground || !musicEnabled || !focused) return false
        return try { player.isPlaying } catch (e: IllegalStateException) { false }
    }

    private fun fadeOutDuration(from: Float): Long = (FADE_OUT_MS * from.coerceIn(0f, 1f)).toLong().coerceAtLeast(STEP_MS)
    private fun fadeInDuration(from: Float): Long = (FADE_IN_MS * (1f - from.coerceIn(0f, 1f))).toLong().coerceAtLeast(STEP_MS)

    private fun startFade(kind: Fade, duration: Long) {
        handler.removeCallbacks(fadeStep)
        fade = kind
        fadeFrom = volume
        fadeDuration = duration
        fadeStartedAt = SystemClock.uptimeMillis()
        handler.postDelayed(fadeStep, STEP_MS)
    }

    private fun cancelFade() {
        handler.removeCallbacks(fadeStep)
        fade = Fade.NONE
    }

    private fun onFadeStep() {
        if (released || fade == Fade.NONE) return
        val player = music
        if (player == null) {
            fade = Fade.NONE
            return
        }
        val progress = (SystemClock.uptimeMillis() - fadeStartedAt).toFloat() / fadeDuration
        when (fade) {
            Fade.OUT -> {
                if (progress >= 1f) {
                    fade = Fade.NONE
                    releasePlayer()
                    if (foreground && musicEnabled && focused) startTrack(fadeIn = true) else fadeInOnStart = true
                } else {
                    applyVolume(player, fadeOutVolume(fadeFrom, progress))
                    handler.postDelayed(fadeStep, STEP_MS)
                }
            }
            Fade.IN -> {
                if (progress >= 1f) {
                    fade = Fade.NONE
                    applyVolume(player, 1f)
                } else {
                    applyVolume(player, fadeInVolume(fadeFrom, progress))
                    handler.postDelayed(fadeStep, STEP_MS)
                }
            }
            Fade.NONE -> {}
        }
    }

    /** Called before playback stops for pause, focus loss, or music being turned off. */
    private fun stopFadesForInterruption() {
        val wasFading = fade != Fade.NONE
        cancelFade()
        val player = music ?: return
        if (loadedRes != trackRes) {
            // Interrupted while fading out to a different track: drop the old player so resume loads the new one.
            releasePlayer()
            fadeInOnStart = true
        } else if (wasFading) {
            // Interrupted mid fade-in (or fading back up) of the current track: resume it at full volume.
            applyVolume(player, 1f)
        }
    }

    private fun abandonFocus() {
        val request = focusRequest
        focusRequest = null
        focused = false
        stopFadesForInterruption()
        pausePlayer()
        pool.autoPause()
        if (request != null) manager.abandonAudioFocusRequest(request)
    }

    private fun update() {
        if (released) return
        if (!foreground || !musicEnabled || muted) {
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
                            stopFadesForInterruption()
                            pausePlayer()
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
        val player = music
        if (player != null && loadedRes != trackRes) {
            // A stale player for a previous track should never resume.
            cancelFade()
            releasePlayer()
            fadeInOnStart = true
        }
        if (music == null) {
            startTrack(fadeIn = fadeInOnStart)
            return
        }
        if (fade == Fade.OUT) return // Let the fade-out finish; it starts the new track.
        startPlayer()
    }

    private fun startTrack(fadeIn: Boolean) {
        fadeInOnStart = false
        val created = try { MediaPlayer.create(context, trackRes, attributes, 0) } catch (e: Exception) { null } ?: return
        created.isLooping = true
        music = created
        loadedRes = trackRes
        applyVolume(created, if (fadeIn) 0f else 1f)
        startPlayer()
        if (fadeIn) startFade(Fade.IN, FADE_IN_MS)
    }

    private fun startPlayer() {
        try { music?.start() } catch (e: IllegalStateException) { }
    }

    private fun pausePlayer() {
        try { music?.pause() } catch (e: IllegalStateException) { }
    }

    private fun applyVolume(player: MediaPlayer, value: Float) {
        volume = value.coerceIn(0f, 1f)
        try { player.setVolume(volume, volume) } catch (e: IllegalStateException) { }
    }

    private fun releasePlayer() {
        val player = music
        music = null
        loadedRes = 0
        volume = 1f
        if (player != null) {
            try { player.release() } catch (e: Exception) { }
        }
    }

    fun tick(rate: Float) {
        if (ready && foreground && effectsEnabled && !muted && (!musicEnabled || focused)) {
            pool.play(tap, 0.8f, 0.8f, 1, 0, rate)
        }
    }

    fun release() {
        released = true
        foreground = false
        cancelFade()
        handler.removeCallbacksAndMessages(null)
        abandonFocus()
        releasePlayer()
        pool.release()
    }

    // Test hooks: read-only view of the player state.
    internal fun debugLoadedRes(): Int = loadedRes
    internal fun debugTrackRes(): Int = trackRes
    internal fun debugVolume(): Float = volume
    internal fun debugHasPlayer(): Boolean = music != null
    internal fun debugIsPlaying(): Boolean = try { music?.isPlaying == true } catch (e: IllegalStateException) { false }
    internal fun debugFading(): Boolean = fade != Fade.NONE

    private companion object {
        const val STEP_MS = 20L
        const val FADE_OUT_MS = 280L
        const val FADE_IN_MS = 380L
    }
}
