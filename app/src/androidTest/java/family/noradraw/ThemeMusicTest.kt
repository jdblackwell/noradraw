package family.noradraw

import android.media.MediaMetadataRetriever
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ThemeMusicTest {
    @Test fun categoriesMapToTheirOwnTracks() {
        assertEquals(R.raw.music_dragons, trackResForTheme("dragons"))
        assertEquals(R.raw.music_pop_heroes, trackResForTheme("heroes"))
        assertEquals(R.raw.music_animals, trackResForTheme("animals"))
        assertEquals(R.raw.music_holidays, trackResForTheme("holidays"))
        assertEquals(R.raw.music_oceans, trackResForTheme("ocean"))
        assertEquals(R.raw.music_space, trackResForTheme("space"))
        // Fantasy keeps the dreamy synth-pop default track.
        assertEquals(R.raw.coloring_music, trackResForTheme("fantasy"))
    }

    @Test fun categoryNamesAreMatchedLoosely() {
        for (name in listOf("Dragons", " dragon ", "DRAGON")) assertEquals(name, R.raw.music_dragons, trackResForTheme(name))
        for (name in listOf("Pop heroes", "Pop Heroes", "pop-heroes", "pop_heroes", "popheroes", "hero"))
            assertEquals(name, R.raw.music_pop_heroes, trackResForTheme(name))
        for (name in listOf("Animal", "Animals")) assertEquals(name, R.raw.music_animals, trackResForTheme(name))
        for (name in listOf("Holiday", "Holidays")) assertEquals(name, R.raw.music_holidays, trackResForTheme(name))
        for (name in listOf("Ocean", "Oceans", "oceans")) assertEquals(name, R.raw.music_oceans, trackResForTheme(name))
        assertEquals(R.raw.coloring_music, trackResForTheme("Fantasy"))
        assertEquals(R.raw.music_space, trackResForTheme("Space "))
    }

    @Test fun bookScreenAndUnknownCategoriesUseTheDefaultTrack() {
        assertEquals(R.raw.coloring_music, trackResForTheme(null))
        assertEquals(R.raw.coloring_music, trackResForTheme(""))
        assertEquals(R.raw.coloring_music, trackResForTheme("family"))
        assertEquals(R.raw.coloring_music, trackResForTheme("Family"))
        assertEquals(R.raw.coloring_music, trackResForTheme("dinosaurs"))
    }

    @Test fun everyCategoryTrackIsAPlayableLoopLengthResource() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val tracks = listOf("dragons", "heroes", "animals", "holidays", "ocean", "space", "fantasy", null)
            .map { trackResForTheme(it) }.distinct()
        assertEquals(7, tracks.size)
        for (res in tracks) {
            val retriever = MediaMetadataRetriever()
            try {
                context.resources.openRawResourceFd(res).use { fd ->
                    retriever.setDataSource(fd.fileDescriptor, fd.startOffset, fd.length)
                }
                val ms = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toLong()
                assertTrue("track $res duration $ms", ms in 25_000..45_000)
            } finally {
                retriever.release()
            }
        }
    }

    private fun onMain(block: () -> Unit) = InstrumentationRegistry.getInstrumentation().runOnMainSync(block)

    private fun waitUntil(timeoutMs: Long = 3000, condition: () -> Boolean): Boolean {
        val end = SystemClock.uptimeMillis() + timeoutMs
        while (SystemClock.uptimeMillis() < end) {
            var ok = false
            onMain { ok = condition() }
            if (ok) return true
            SystemClock.sleep(20)
        }
        var ok = false
        onMain { ok = condition() }
        return ok
    }

    private fun settled(audio: StudioAudio, res: Int) = waitUntil {
        audio.debugLoadedRes() == res && audio.debugIsPlaying() && !audio.debugFading() && audio.debugVolume() == 1f
    }

    @Test fun fadeCurvesAreSmoothAndClamped() {
        assertEquals(0f, fadeEase(0f), 1e-6f)
        assertEquals(1f, fadeEase(1f), 1e-6f)
        assertEquals(0.5f, fadeEase(0.5f), 1e-6f)
        assertEquals(0f, fadeEase(-1f), 1e-6f)
        assertEquals(1f, fadeEase(2f), 1e-6f)
        var last = -1f
        for (i in 0..20) {
            val v = fadeEase(i / 20f)
            assertTrue(v >= last)
            last = v
        }
        assertEquals(1f, fadeOutVolume(1f, 0f), 1e-6f)
        assertEquals(0f, fadeOutVolume(1f, 1f), 1e-6f)
        assertEquals(0.2f, fadeOutVolume(0.4f, 0.5f), 1e-5f)
        assertEquals(0f, fadeInVolume(0f, 0f), 1e-6f)
        assertEquals(1f, fadeInVolume(0f, 1f), 1e-6f)
        assertEquals(0.7f, fadeInVolume(0.4f, 0.5f), 1e-5f)
    }

    @Test fun trackChangeFadesOutThenFadesInTheNewTrack() {
        lateinit var audio: StudioAudio
        onMain { audio = StudioAudio(InstrumentationRegistry.getInstrumentation().targetContext); audio.resume(); audio.setTheme("fantasy") }
        try {
            assertTrue("default track starts", settled(audio, R.raw.coloring_music))
            onMain { audio.setTheme("dragons") }
            onMain {
                assertEquals(R.raw.coloring_music, audio.debugLoadedRes())
                assertTrue(audio.debugFading())
            }
            SystemClock.sleep(120)
            onMain { assertTrue("fading down", audio.debugVolume() < 1f) }
            assertTrue("dragons faded in", settled(audio, R.raw.music_dragons))
            onMain { assertEquals(R.raw.music_dragons, audio.debugTrackRes()) }
        } finally {
            onMain { audio.release() }
        }
    }

    @Test fun rapidSwitchesLoadOnlyTheLastTrackAndReturningMidFadeKeepsTheTrack() {
        lateinit var audio: StudioAudio
        onMain { audio = StudioAudio(InstrumentationRegistry.getInstrumentation().targetContext); audio.resume() }
        try {
            assertTrue(settled(audio, R.raw.coloring_music))
            onMain { audio.setTheme("dragons"); audio.setTheme("heroes"); audio.setTheme("ocean") }
            SystemClock.sleep(100)
            onMain { assertEquals("still fading out the old track", R.raw.coloring_music, audio.debugLoadedRes()) }
            assertTrue(settled(audio, R.raw.music_oceans))

            // Start switching away, then jump back to the same track before it finishes fading out.
            onMain { audio.setTheme("space") }
            SystemClock.sleep(80)
            onMain { audio.setTheme("ocean") }
            SystemClock.sleep(60)
            onMain {
                assertEquals(R.raw.music_oceans, audio.debugLoadedRes())
                assertTrue(audio.debugIsPlaying())
            }
            assertTrue(settled(audio, R.raw.music_oceans))

            // Same category family (null and fantasy share the default track) never restarts.
            onMain { audio.setTheme(null) }
            SystemClock.sleep(80)
            onMain { audio.setTheme("holidays") }
            assertTrue(settled(audio, R.raw.music_holidays))
        } finally {
            onMain { audio.release() }
        }
    }

    @Test fun pauseResumeAndReleaseDuringTransitionStayConsistent() {
        lateinit var audio: StudioAudio
        onMain { audio = StudioAudio(InstrumentationRegistry.getInstrumentation().targetContext); audio.resume() }
        try {
            assertTrue(settled(audio, R.raw.coloring_music))
            // Pause in the middle of fading out to a new track.
            onMain { audio.setTheme("animals"); audio.pause() }
            onMain {
                assertFalse(audio.debugFading())
                assertEquals(R.raw.music_animals, audio.debugTrackRes())
            }
            SystemClock.sleep(500)
            onMain {
                assertFalse("no fade continues while paused", audio.debugIsPlaying())
                audio.resume()
            }
            assertTrue("resume plays the newly selected track", settled(audio, R.raw.music_animals))

            // Turning music off mid-transition, switching again, then turning it back on.
            onMain { audio.setTheme("space") }
            SystemClock.sleep(60)
            onMain { audio.setMusic(false); audio.setTheme("holidays"); audio.setMusic(true) }
            assertTrue(settled(audio, R.raw.music_holidays))

            // Release during a transition must not throw or leave callbacks running.
            onMain { audio.setTheme("dragons") }
            SystemClock.sleep(60)
            onMain { audio.release(); audio.setTheme("ocean"); audio.resume(); audio.pause() }
            SystemClock.sleep(500)
            onMain {
                assertFalse(audio.debugHasPlayer())
                assertFalse(audio.debugFading())
            }
        } finally {
            onMain { audio.release() }
        }
    }
}
