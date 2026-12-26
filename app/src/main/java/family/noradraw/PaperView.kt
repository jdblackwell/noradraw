package family.noradraw

import android.content.Context
import android.graphics.*
import android.view.MotionEvent
import android.view.View
import kotlin.math.*

enum class Tool { Fill, Brush, PaintOver }

class PaperView(context: Context, val sheet: Sheet) : View(context) {
    var tool = Tool.Fill
    var pigment = Color.MAGENTA
    var erasing = false
    private val activePigment get() = if (erasing) Color.WHITE else pigment
    var radius = 12f
    var finished: () -> Unit = {}
    private var zoom = 1f
    private var panX = 0f
    private var panY = 0f
    private var lastX = 0f
    private var lastY = 0f
    private var span = 1f
    private var midX = 0f
    private var midY = 0f
    private var navigating = false
    private var painting = false
    private val scale get() = min(width.toFloat()/sheet.w,height.toFloat()/sheet.h)*zoom
    private val left get() = (width-sheet.w*scale)/2+panX
    private val top get() = (height-sheet.h*scale)/2+panY

    init { contentDescription = "Coloring paper. Use two fingers to zoom and move."; isClickable = true }
    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(Color.rgb(242,235,226))
        drawLayers(canvas,sheet.layer,sheet.line,RectF(left,top,left+sheet.w*scale,top+sheet.h*scale))
    }
    private fun constrain() {
        val x = max(0f,(sheet.w*scale-width)/2)
        val y = max(0f,(sheet.h*scale-height)/2)
        panX = panX.coerceIn(-x,x)
        panY = panY.coerceIn(-y,y)
    }
    private fun dab(x: Float,y: Float) {
        sheet.stroke(lastX,lastY,x,y,radius,activePigment)
        lastX = x; lastY = y
    }
    override fun performClick(): Boolean { super.performClick(); return true }
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val x = (e.x-left)/scale
        val y = (e.y-top)/scale
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                navigating = false
                painting = sheet.start(x,y,free = tool == Tool.PaintOver)
                lastX = x; lastY = y
                if (painting && tool != Tool.Fill) dab(x,y)
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                if (painting) sheet.cancel()
                painting = false; navigating = true
                midX = (e.getX(0)+e.getX(1))/2; midY = (e.getY(0)+e.getY(1))/2
                span = hypot(e.getX(0)-e.getX(1),e.getY(0)-e.getY(1)).coerceAtLeast(1f)
            }
            MotionEvent.ACTION_MOVE -> if (navigating && e.pointerCount == 2) {
                val mx = (e.getX(0)+e.getX(1))/2; val my = (e.getY(0)+e.getY(1))/2
                val distance = hypot(e.getX(0)-e.getX(1),e.getY(0)-e.getY(1)).coerceAtLeast(1f)
                val previous = zoom
                zoom = (zoom*distance/span).coerceIn(1f,8f)
                panX = mx-width/2f-(midX-width/2f-panX)*zoom/previous
                panY = my-height/2f-(midY-height/2f-panY)*zoom/previous
                constrain()
                midX = mx; midY = my; span = distance
            } else if (painting && tool != Tool.Fill) {
                for (i in 0 until e.historySize) dab((e.getHistoricalX(i)-left)/scale,(e.getHistoricalY(i)-top)/scale)
                dab(x,y)
            }
            MotionEvent.ACTION_UP -> {
                if (painting) {
                    if (tool == Tool.Fill) sheet.fill(activePigment) else dab(x,y)
                    if (sheet.commit()) finished()
                    performClick()
                }
                painting = false
                parent?.requestDisallowInterceptTouchEvent(false)
            }
            MotionEvent.ACTION_CANCEL -> {
                sheet.cancel(); painting = false
                parent?.requestDisallowInterceptTouchEvent(false)
            }
        }
        invalidate()
        return true
    }
}
