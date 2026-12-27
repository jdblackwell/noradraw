package family.noradraw

import android.media.MediaMetadataRetriever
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
        // Fantasy keeps Cloud Carousel Waltz, which is also the default.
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

    @Test fun bookScreenAndUnknownCategoriesUseTheDefaultWaltz() {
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
}
