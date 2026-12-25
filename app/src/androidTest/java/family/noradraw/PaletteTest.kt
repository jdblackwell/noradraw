package family.noradraw

import org.junit.Assert.*
import org.junit.Test

class PaletteTest {
    @Test fun crayonBoxKeepsQuickColorsAndHasFiftyUniqueOpaqueCrayons() {
        val quick = listOf(
            "Berry" to 0xffdb507f, "Peach" to 0xfff4ac89, "Sun" to 0xffffcc47,
            "Leaf" to 0xff60aa73, "Lagoon" to 0xff39b5ad, "Sky" to 0xff62b2ef,
            "Blue" to 0xff4b68bb, "Violet" to 0xff9165cc, "Cocoa" to 0xff976548,
            "Ink" to 0xff3b3141, "Cream" to 0xffffe3ba, "Silver" to 0xffaeb8cb
        )
        assertEquals(50,crayonPalette.size)
        assertEquals(50,crayonPalette.distinctBy { it.name }.size)
        assertEquals(50,crayonPalette.distinctBy { it.argb }.size)
        assertTrue(crayonPalette.all { it.argb ushr 24 == 0xffL })
        assertEquals(quick,crayonPalette.take(12).map { it.name to it.argb })
    }
}
