package family.noradraw

import android.content.Context
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TopBarUiTest {
    @get:Rule(order = 0)
    val clearAudioPrefs = object : ExternalResource() {
        override fun before() = clearStudioAudioPrefs()
        override fun after() = clearStudioAudioPrefs()
    }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private fun clearStudioAudioPrefs() {
        InstrumentationRegistry.getInstrumentation().targetContext
            .getSharedPreferences("studio_audio", Context.MODE_PRIVATE).edit().clear().commit()
    }

    private fun openColoringPage() {
        compose.onNode(hasText("Hatchling hello") and hasText("Quick Color")).performClick()

        compose.waitUntil(20_000) {
            compose.onAllNodesWithContentDescription("Back to book").fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun waitForPaper() {
        compose.waitUntil(20_000) {
            compose.onAllNodesWithText("▧ Fill").fetchSemanticsNodes().isNotEmpty() &&
                compose.onAllNodesWithTag("coloring-paper").fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun tapPaper(fx: Float, fy: Float) {
        compose.onNodeWithTag("coloring-paper").performTouchInput {
            click(Offset(width * fx, height * fy))
        }
        compose.waitForIdle()
    }

    private fun undoReady() = runCatching {
        compose.onNodeWithContentDescription("Undo").assertIsEnabled()
    }.isSuccess

    private fun fillPaper() {
        waitForPaper()
        // Tap open white space on Hatchling hello; the page is letterboxed inside the paper view.
        for ((fx, fy) in listOf(0.18f to 0.22f, 0.82f to 0.28f, 0.50f to 0.18f, 0.50f to 0.50f)) {
            tapPaper(fx, fy)
            val filled = runCatching {
                compose.waitUntil(4_000) { undoReady() }
            }.isSuccess
            if (filled) return
        }
        compose.onNodeWithContentDescription("Undo").assertIsEnabled()
    }

    private fun assertSpeakerTarget(label: String) {
        val button = compose.onNodeWithContentDescription(label)
        button.assertIsDisplayed()
        button.assertWidthIsAtLeast(48.dp)
        button.assertHeightIsAtLeast(48.dp)
    }

    private fun toggleSpeakerAndOpenSettings() {
        assertSpeakerTarget("Sound on")
        compose.onNodeWithContentDescription("Sound on").performClick()
        compose.onNodeWithContentDescription("Sound off").assertIsDisplayed()
        compose.onNodeWithContentDescription("Sound on").assertDoesNotExist()
        compose.onNodeWithContentDescription("Sound off").performClick()
        compose.onNodeWithContentDescription("Sound on").assertIsDisplayed()
        compose.onNodeWithContentDescription("Sound on").performTouchInput { longClick() }
        compose.onNodeWithText("Background music").assertIsDisplayed()
        compose.onNodeWithText("Sound effects").assertIsDisplayed()
        compose.onNodeWithText("Done").performClick()
        compose.onNodeWithContentDescription("Sound on").assertIsDisplayed()
    }

    @Test fun bookScreenSoundUsesTheSameSpeakerPill() {
        compose.onNodeWithText("NoraDraw").assertIsDisplayed()
        compose.onNodeWithText("Sound").assertDoesNotExist()
        toggleSpeakerAndOpenSettings()
    }

    @Test fun bookAndColoringShareTheMuteToggle() {
        compose.onNodeWithContentDescription("Sound on").performClick()
        compose.onNodeWithContentDescription("Sound off").assertIsDisplayed()
        openColoringPage()
        compose.onNodeWithContentDescription("Sound off").assertIsDisplayed()
        compose.onNodeWithContentDescription("Back to book").performClick()
        compose.onNodeWithText("NoraDraw").assertIsDisplayed()
        compose.onNodeWithContentDescription("Sound off").assertIsDisplayed()
    }

    @Test fun coloringTopBarUsesIconsAndCentersTheTitle() {
        openColoringPage()
        waitForPaper()
        compose.onNodeWithText("‹ Book").assertDoesNotExist()
        compose.onNodeWithText("Sound").assertDoesNotExist()
        compose.onNodeWithText("↶ Undo").assertDoesNotExist()
        compose.onNodeWithText("↷ Redo").assertDoesNotExist()
        compose.onNodeWithText("Hatchling hello").assertIsDisplayed()
        for (label in listOf("Back to book", "Sound on", "Undo", "Redo")) {
            val button = compose.onNodeWithContentDescription(label)
            button.assertIsDisplayed()
            button.assertWidthIsAtLeast(48.dp)
            button.assertHeightIsAtLeast(48.dp)
        }
        compose.onNodeWithContentDescription("Undo").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Redo").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Back to book").performClick()
        compose.onNodeWithText("NoraDraw").assertIsDisplayed()
    }

    @Test fun undoAndRedoSitBelowTheColorSwatchesAndDimWhenUnavailable() {
        openColoringPage()
        waitForPaper()
        compose.onNodeWithContentDescription("Undo").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Redo").assertIsNotEnabled()
        val swatches = compose.onNodeWithTag("color-swatches").getUnclippedBoundsInRoot()
        val undoRedo = compose.onNodeWithTag("undo-redo").getUnclippedBoundsInRoot()
        val title = compose.onNodeWithTag("coloring-title").getUnclippedBoundsInRoot()
        assertTrue("Undo/Redo sit below the color swatches", undoRedo.top >= swatches.bottom)
        assertTrue("Undo/Redo sit below the coloring title", undoRedo.top > title.bottom)
        fillPaper()
        compose.onNodeWithContentDescription("Undo").assertIsEnabled()
        compose.onNodeWithContentDescription("Redo").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Undo").performClick()
        compose.onNodeWithContentDescription("Undo").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Redo").assertIsEnabled()
        compose.onNodeWithContentDescription("Redo").performClick()
        compose.onNodeWithContentDescription("Undo").assertIsEnabled()
        compose.onNodeWithContentDescription("Redo").assertIsNotEnabled()
    }

    @Test fun soundTapMutesAndLongPressOpensAudioSettings() {
        openColoringPage()
        toggleSpeakerAndOpenSettings()
    }
}
