package family.noradraw

import android.graphics.Bitmap
import android.graphics.Color
import android.view.MotionEvent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ColoringTest {
    private fun dividedPage(): Bitmap {
        val line = Bitmap.createBitmap(40,40,Bitmap.Config.ARGB_8888)
        line.eraseColor(Color.WHITE)
        for (y in 0 until 40) line.setPixel(20,y,Color.BLACK)
        return line
    }

    @Test fun regionsHistoryAndImports() {
        val s = Sheet(cleaned(dividedPage(),160))
        assertTrue(s.start(2f,2f))
        s.fill(Color.RED)
        assertTrue(s.commit())
        assertEquals(Color.WHITE,s.layer.getPixel(21,2))
        assertFalse(s.start(20f,4f,free = false))
        assertTrue(s.start(3f,4f,free = false))
        s.stroke(3f,4f,37f,4f,4f,Color.BLUE)
        assertTrue(s.commit())
        assertEquals(Color.BLUE,s.layer.getPixel(19,4))
        assertEquals(Color.WHITE,s.layer.getPixel(20,4))
        assertEquals(Color.WHITE,s.layer.getPixel(22,4))
        s.undo()
        assertEquals(Color.RED,s.layer.getPixel(19,4))
        s.redo()
        assertEquals(Color.BLUE,s.layer.getPixel(19,4))
    }

    @Test fun paintOverCrossesInkAndCanStartOnIt() {
        val s = Sheet(dividedPage())
        for (startX in listOf(10f,20f)) {
            assertTrue(s.start(startX,10f,free = true))
            s.stroke(startX,10f,30f,10f,3f,Color.BLUE)
            assertTrue(s.commit())
            for (x in 19..21) assertEquals(Color.BLUE,s.layer.getPixel(x,10))
            assertTrue(s.undo())
            for (x in 19..21) assertEquals(Color.WHITE,s.layer.getPixel(x,10))
            assertTrue(s.redo())
            for (x in 19..21) assertEquals(Color.BLUE,s.layer.getPixel(x,10))
            assertTrue(s.undo())
        }
    }

    @Test fun secondFingerCancelsBrush() = checkPinchCancellation(Tool.Brush,5f)

    @Test fun secondFingerCancelsPaintOverOnInk() = checkPinchCancellation(Tool.PaintOver,20f)

    private fun checkPinchCancellation(tool: Tool,firstX: Float) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.runOnMainSync {
            val s=Sheet(dividedPage())
            val view=PaperView(instrumentation.targetContext,s)
            view.layout(0,0,40,40)
            view.tool=tool
            fun send(action: Int, count: Int, secondX: Float=30f) {
                val props=Array(count) { i -> MotionEvent.PointerProperties().apply { id=i; toolType=MotionEvent.TOOL_TYPE_FINGER } }
                val coords=Array(count) { i -> MotionEvent.PointerCoords().apply { x=if(i==0) firstX else secondX; y=10f; pressure=1f; size=1f } }
                val e=MotionEvent.obtain(1L,2L,action,count,props,coords,0,0,1f,1f,0,0,0,0)
                view.onTouchEvent(e)
                e.recycle()
            }
            send(MotionEvent.ACTION_DOWN,1)
            assertEquals(view.pigment,s.layer.getPixel(firstX.toInt(),10))
            send(MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT),2)
            send(MotionEvent.ACTION_MOVE,2,36f)
            send(MotionEvent.ACTION_POINTER_UP or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT),2)
            send(MotionEvent.ACTION_UP,1)
            assertEquals(Color.WHITE,s.layer.getPixel(firstX.toInt(),10))
            assertFalse(s.canUndo)
        }
    }

    /** Drives PaperView with one-finger touch events on a 40x40 page (view pixels == page pixels). */
    private inner class TouchDriver(val tool: Tool, val erasing: Boolean, val pigment: Int = Color.RED) {
        val sheet = Sheet(dividedPage())
        private val view: PaperView
        init {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            view = PaperView(context,sheet)
            view.layout(0,0,40,40)
            view.tool = tool
            view.erasing = erasing
            view.pigment = pigment
            view.radius = 3f
        }
        private fun send(action: Int,x: Float,y: Float) {
            val e = MotionEvent.obtain(1L,2L,action,x,y,0)
            view.onTouchEvent(e)
            e.recycle()
        }
        fun tap(x: Float,y: Float) { send(MotionEvent.ACTION_DOWN,x,y); send(MotionEvent.ACTION_UP,x,y) }
        fun drag(ax: Float,ay: Float,bx: Float,by: Float) {
            send(MotionEvent.ACTION_DOWN,ax,ay)
            send(MotionEvent.ACTION_MOVE,(ax+bx)/2,(ay+by)/2)
            send(MotionEvent.ACTION_MOVE,bx,by)
            send(MotionEvent.ACTION_UP,bx,by)
        }
        fun pixel(x: Int,y: Int) = sheet.layer.getPixel(x,y)
    }

    private fun paintBothSides(driver: TouchDriver) {
        driver.sheet.start(5f,30f); driver.sheet.fill(Color.RED); assertTrue(driver.sheet.commit())
        driver.sheet.start(30f,30f); driver.sheet.fill(Color.RED); assertTrue(driver.sheet.commit())
    }

    @Test fun fillEraseClearsOnlyTheTappedRegion() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val d = TouchDriver(Tool.Fill,erasing = true)
            paintBothSides(d)
            d.tap(5f,10f)
            assertEquals(Color.WHITE,d.pixel(5,10))
            assertEquals(Color.WHITE,d.pixel(19,10))
            assertEquals(Color.WHITE,d.pixel(20,10))
            assertEquals(Color.RED,d.pixel(21,10))
            assertEquals(Color.RED,d.pixel(30,10))
            assertTrue(d.sheet.canUndo)
            // Fill without Erase still paints the selected crayon.
            val f = TouchDriver(Tool.Fill,erasing = false,pigment = Color.BLUE)
            f.tap(30f,10f)
            assertEquals(Color.BLUE,f.pixel(30,10))
            assertEquals(Color.WHITE,f.pixel(5,10))
        }
    }

    @Test fun brushEraseStaysInsideStartingRegion() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val d = TouchDriver(Tool.Brush,erasing = true)
            paintBothSides(d)
            d.drag(5f,10f,35f,10f)
            assertEquals(Color.WHITE,d.pixel(5,10))
            assertEquals(Color.WHITE,d.pixel(19,10))
            assertEquals(Color.RED,d.pixel(22,10))
            assertEquals(Color.RED,d.pixel(35,10))
            assertTrue(d.sheet.undo())
            assertEquals(Color.RED,d.pixel(5,10))
        }
    }

    @Test fun paintOverEraseCrossesInkAndUndoRedoRestoresPaint() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            for (startX in listOf(5f,20f)) {
                val d = TouchDriver(Tool.PaintOver,erasing = true)
                paintBothSides(d)
                // Paint across the dividing line first so the ink pixels themselves carry paint.
                d.sheet.start(5f,10f,free = true); d.sheet.stroke(5f,10f,35f,10f,3f,Color.RED); assertTrue(d.sheet.commit())
                for (x in listOf(5,19,20,21,35)) assertEquals(Color.RED,d.pixel(x,10))
                d.drag(startX,10f,35f,10f)
                fun checkErasedPath() {
                    for (x in listOf(19,20,21,35)) assertEquals("start $startX x $x",Color.WHITE,d.pixel(x,10))
                    assertEquals(if (startX == 5f) Color.WHITE else Color.RED,d.pixel(5,10))
                    assertEquals(Color.RED,d.pixel(5,30))
                }
                checkErasedPath()
                assertTrue(d.sheet.undo())
                for (x in listOf(5,19,20,21,35)) assertEquals(Color.RED,d.pixel(x,10))
                assertTrue(d.sheet.redo())
                checkErasedPath()
            }
        }
    }

    @Test fun catalogManifestResolvesImagesAndThemes() {
        val catalog = parseCatalog("""{
            "version":1, "updatedAt":"2026-12-25",
            "themes":[{"id":"space","title":"Space"}],
            "pages":[{"id":"rocket-in-space","title":"Rocket in Space","theme":"space","level":1,
                "license":"CC0-1.0","attribution":"NoraDraw Catalog","image":"pages/rocket-in-space.png",
                "thumb":"thumbs/rocket-in-space.png","width":768,"height":768}]
        }""")
        assertEquals(listOf(CatalogTheme("space","Space")),catalog.themes)
        val entry = catalog.pages.single()
        assertEquals("rocket-in-space",entry.id)
        assertEquals("Rocket in Space",entry.title)
        assertEquals("space",entry.theme)
        assertEquals(1,entry.level)
        assertEquals("https://noradraw-catalog.pages.dev/pages/rocket-in-space.png",entry.imageUrl.toString())
        assertEquals("https://noradraw-catalog.pages.dev/thumbs/rocket-in-space.png",entry.thumbUrl.toString())
    }

    @Test fun catalogPageAndDrawingSurviveReopening() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val book = Book(context)
        val id = "rocket_test-" + java.util.UUID.randomUUID()
        val line = dividedPage()
        assertFalse(book.hasCatalogPage(id))
        val page = book.addCatalogPage(id,"Rocket in Space","space",1,line)
        assertTrue(page.id.startsWith("cat-") && '_' !in page.id)
        assertEquals(Page(page.id,"Rocket in Space","space",1),page)
        val drawing = book.newDrawing(page)
        val sheet = Sheet(book.outline(page))
        assertTrue(sheet.start(5f,10f))
        sheet.fill(Color.GREEN)
        assertTrue(sheet.commit())
        book.save(drawing,sheet.layer)

        val reopened = Book(context)
        assertTrue(reopened.hasCatalogPage(id))
        assertEquals(page,reopened.addCatalogPage(id,"Changed","ocean",2,sheet.layer))
        val pages = reopened.pages()
        assertEquals(listOf(page),pages.filter { it.id==page.id })
        assertEquals(Color.BLACK,reopened.cover(page).getPixel(20,10))
        assertEquals(Color.BLACK,reopened.outline(page).getPixel(20,10))
        val saved = reopened.drawings(pages).single { it.id==drawing.id }
        assertEquals(page,saved.page)
        assertEquals(Color.GREEN,reopened.readPaint(saved)!!.getPixel(5,10))
    }

    @Test fun savedCopyCanBeReopenedIndependently() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val book=Book(context)
        val page=book.addPage(dividedPage())
        val first=book.newDrawing(page)
        val second=book.newDrawing(page)
        val s=Sheet(book.outline(page))
        s.start(3f,2f); s.fill(Color.GREEN); s.commit()
        book.save(first,s.layer)
        book.save(second,Sheet(book.outline(page)).layer)
        val reopened=Book(context)
        assertEquals(Color.GREEN,reopened.readPaint(first)!!.getPixel(5,10))
        assertEquals(Color.WHITE,reopened.readPaint(second)!!.getPixel(5,10))
        assertTrue(reopened.drawings(reopened.pages()).containsAll(listOf(first,second)))
    }

    private fun savedDrawing(book: Book, page: Page): Drawing {
        val drawing = book.newDrawing(page)
        val sheet = Sheet(book.outline(page))
        assertTrue(sheet.start(5f,10f))
        sheet.fill(Color.GREEN)
        assertTrue(sheet.commit())
        book.save(drawing,sheet.layer)
        return drawing
    }

    @Test fun onlyImportedTemplatesCanBeRemoved() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val book = Book(context)
        val builtin = book.pages().filter { !it.id.startsWith("cat-") && !it.id.startsWith("family-") }
        assertTrue(builtin.isNotEmpty())
        for (page in builtin) {
            assertFalse(page.id,book.isImported(page))
            assertFalse(page.id,book.removeImportedPage(page))
            assertTrue(page.id,book.pages().contains(page))
        }
        assertTrue(book.isImported(book.addPage(dividedPage())))
        assertTrue(book.isImported(book.addCatalogPage("remove_kind-" + java.util.UUID.randomUUID(),"Rocket","space",1,dividedPage())))
    }

    @Test fun removingUnusedImportedTemplatesDeletesThem() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val book = Book(context)
        val id = "remove_unused-" + java.util.UUID.randomUUID()
        val catalog = book.addCatalogPage(id,"Rocket in Space","space",1,dividedPage())
        val family = book.addPage(dividedPage())
        for (page in listOf(catalog,family)) {
            assertTrue(book.pages().contains(page))
            assertTrue(book.removeImportedPage(page))
            assertFalse(book.pages().any { it.id==page.id })
            assertFalse(java.io.File(context.filesDir,"pages/${page.id}.png").exists())
            assertFalse(java.io.File(context.filesDir,"archived-pages/${page.id}.png").exists())
        }
        assertFalse(book.hasCatalogPage(id))
        assertFalse(Book(context).pages().any { it.id==catalog.id || it.id==family.id })
    }

    @Test fun removedTemplateKeepsItsColoredPictures() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val book = Book(context)
        for (page in listOf(book.addCatalogPage("remove_colored-" + java.util.UUID.randomUUID(),"Rocket in Space","space",1,dividedPage()),
            book.addPage(dividedPage()))) {
            val drawing = savedDrawing(book,page)
            assertTrue(book.removeImportedPage(page))
            val reopened = Book(context)
            assertFalse(reopened.pages().any { it.id==page.id })
            assertFalse(java.io.File(context.filesDir,"pages/${page.id}.png").exists())
            val kept = reopened.drawings(reopened.pages()).single { it.id==drawing.id }
            assertEquals(page,kept.page)
            assertEquals(Color.BLACK,reopened.outline(kept.page).getPixel(20,10))
            assertEquals(Color.GREEN,reopened.readPaint(kept)!!.getPixel(5,10))
        }
    }

    @Test fun removedCatalogPageCanBeImportedAgain() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val book = Book(context)
        val id = "remove_again-" + java.util.UUID.randomUUID()
        val page = book.addCatalogPage(id,"Rocket in Space","space",1,dividedPage())
        val drawing = savedDrawing(book,page)
        assertTrue(book.removeImportedPage(page))
        assertFalse(book.hasCatalogPage(id))

        val again = book.addCatalogPage(id,"Rocket in Space","space",1,dividedPage())
        assertEquals(page,again)
        val reopened = Book(context)
        assertTrue(reopened.hasCatalogPage(id))
        assertEquals(listOf(page),reopened.pages().filter { it.id==page.id })
        assertTrue(java.io.File(context.filesDir,"pages/${page.id}.png").isFile)
        assertFalse(java.io.File(context.filesDir,"archived-pages/${page.id}.png").exists())
        assertEquals(page,reopened.drawings(reopened.pages()).single { it.id==drawing.id }.page)
        assertEquals(Color.GREEN,reopened.readPaint(drawing)!!.getPixel(5,10))

        // Removing it a second time still keeps the earlier picture.
        assertTrue(reopened.removeImportedPage(again))
        assertFalse(reopened.pages().any { it.id==page.id })
        assertEquals(Color.BLACK,reopened.outline(reopened.drawings(reopened.pages()).single { it.id==drawing.id }.page).getPixel(20,10))
    }

    @Test fun newFamilyPageDoesNotReuseAnArchivedId() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val book = Book(context)
        val family = book.addPage(dividedPage())
        savedDrawing(book,family)
        assertTrue(book.removeImportedPage(family))
        assertFalse(book.pages().any { it.id==family.id })
        val next = Book(context).addPage(dividedPage())
        assertNotEquals(family.id,next.id)
        assertTrue(next.id.substringAfter('-').toInt() > family.id.substringAfter('-').toInt())
        assertEquals("Family page " + family.id.substringAfter('-'),family.title)
    }
}
