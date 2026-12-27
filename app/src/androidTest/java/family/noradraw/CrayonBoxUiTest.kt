package family.noradraw

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CrayonBoxUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private fun openColoringPage() {
        compose.onNode(hasText("Hatchling hello") and hasText("Quick Color")).performClick()
        compose.waitUntil(8_000) {
            compose.onAllNodesWithContentDescription("Crayon box").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test fun crayonBoxIconOpensTheFullPalette() {
        openColoringPage()
        compose.onNodeWithText("More").assertDoesNotExist()
        compose.onNodeWithText("More colors").assertDoesNotExist()
        val box = compose.onNodeWithContentDescription("Crayon box")
        box.assertIsDisplayed()
        val bounds = box.getUnclippedBoundsInRoot()
        assertTrue("crayon box width ${bounds.width}", bounds.width >= 48.dp)
        assertTrue("crayon box height ${bounds.height}", bounds.height >= 48.dp)
        box.performClick()
        compose.onNodeWithText("Crayon box").assertIsDisplayed()
        compose.onNodeWithContentDescription("Cherry").assertIsDisplayed().performClick()
        compose.onNodeWithContentDescription("Cherry").assertIsDisplayed().assertIsSelected()
    }
}
