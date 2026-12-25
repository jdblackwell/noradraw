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
        assertTrue(s.start(3f,4f))
        s.stroke(3f,4f,37f,4f,4f,Color.BLUE)
        assertTrue(s.commit())
        assertEquals(Color.BLUE,s.layer.getPixel(19,4))
        assertEquals(Color.WHITE,s.layer.getPixel(22,4))
        s.undo()
        assertEquals(Color.RED,s.layer.getPixel(19,4))
        s.redo()
        assertEquals(Color.BLUE,s.layer.getPixel(19,4))
    }

    @Test fun secondFingerCancelsBrush() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.runOnMainSync {
            val s=Sheet(dividedPage())
            val view=PaperView(instrumentation.targetContext,s)
            view.layout(0,0,40,40)
            view.tool=Tool.Brush
            fun send(action: Int, count: Int, secondX: Float=30f) {
                val props=Array(count) { i -> MotionEvent.PointerProperties().apply { id=i; toolType=MotionEvent.TOOL_TYPE_FINGER } }
                val coords=Array(count) { i -> MotionEvent.PointerCoords().apply { x=if(i==0) 5f else secondX; y=10f; pressure=1f; size=1f } }
                val e=MotionEvent.obtain(1L,2L,action,count,props,coords,0,0,1f,1f,0,0,0,0)
                view.onTouchEvent(e)
                e.recycle()
            }
            send(MotionEvent.ACTION_DOWN,1)
            send(MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT),2)
            send(MotionEvent.ACTION_MOVE,2,36f)
            send(MotionEvent.ACTION_POINTER_UP or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT),2)
            send(MotionEvent.ACTION_UP,1)
            assertEquals(Color.WHITE,s.layer.getPixel(5,10))
            assertFalse(s.canUndo)
        }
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
}
