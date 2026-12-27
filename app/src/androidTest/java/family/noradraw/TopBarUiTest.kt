package family.noradraw

import android.content.Context
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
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
        compose.onNodeWithText("Hatchling hello").performClick()
        compose.waitUntil(20_000) {
            compose.onAllNodesWithContentDescription("Back to book").fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun waitForPaper() {
        compose.waitUntil(20_000) {
            compose.onAllNodesWithText("▧ Fill").fetchSemanticsNodes().isNotEmpty() &&
                compose.onAllNodesWithContentDescription("Coloring paper. Use two fingers to zoom and move.")
                    .fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun fillPaper() {
        waitForPaper()
        val paper = compose.onNodeWithContentDescription("Coloring paper. Use two fingers to zoom and move.")
        paper.performTouchInput { click(Offset(width * 0.32f, height * 0.42f)) }
        val filled = runCatching {
            compose.waitUntil(8_000) {
                runCatching { compose.onNodeWithContentDescription("Undo").assertIsEnabled() }.isSuccess
            }
        }.isSuccess
        if (!filled) {
            paper.performTouchInput { click(Offset(width * 0.68f, height * 0.55f)) }
            compose.waitUntil(20_000) {
                runCatching { compose.onNodeWithContentDescription("Undo").assertIsEnabled() }.isSuccess
            }
        }
    }

    @Test fun coloringTopBarUsesIconsAndCentersTheTitle() {
        openColoringPage()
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

    @Test fun undoAndRedoLiveInTheTopBarAndDimWhenUnavailable() {
        openColoringPage()
        compose.onNodeWithContentDescription("Undo").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Redo").assertIsNotEnabled()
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
        compose.onNodeWithContentDescription("Sound on").assertIsDisplayed().performClick()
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
}
