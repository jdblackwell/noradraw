package family.noradraw

import android.graphics.*
import kotlin.math.*

/** Four-connected components. Zero denotes ink; fill and brush use identical labels. */
class Regions(val w: Int,val h: Int, pixels: IntArray) {
    val labels = IntArray(w*h) { if (Color.red(pixels[it]) < 185) 0 else -1 }
    init {
        val queue = IntArray(labels.size)
        var region = 0
        for (start in labels.indices) {
            if (labels[start] != -1) continue
            region++
            var head = 0
            var tail = 0
            fun add(at: Int) {
                if (labels[at] == -1) { labels[at] = region; queue[tail++] = at }
            }
            add(start)
            while (head < tail) {
                val at = queue[head++]
                if (at % w != 0) add(at-1)
                if (at % w < w-1) add(at+1)
                if (at >= w) add(at-w)
                if (at < labels.size-w) add(at+w)
            }
        }
    }
}

class Sheet(val line: Bitmap, saved: Bitmap? = null) {
    val w = line.width
    val h = line.height
    private val colors = IntArray(w*h)
    val regions: Regions
    val layer = Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
    private val past = ArrayDeque<IntArray>()
    private val future = ArrayDeque<IntArray>()
    private var before: IntArray? = null
    private var freeStroke = false
    private var region = 0
    private var altered = false
    val canUndo get() = past.isNotEmpty()
    val canRedo get() = future.isNotEmpty()

    init {
        line.getPixels(colors,0,w,0,0,w,h)
        regions = Regions(w,h,colors)
        colors.fill(Color.WHITE)
        saved?.getPixels(colors,0,w,0,0,w,h)
        refresh()
    }
    private fun refresh() = layer.setPixels(colors,0,w,0,0,w,h)
    fun start(x: Float,y: Float,free: Boolean = false): Boolean {
        if (x < 0 || x >= w || y < 0 || y >= h) return false
        region = regions.labels[y.toInt()*w+x.toInt()]
        if (!free && region == 0) return false
        freeStroke = free
        before = colors.copyOf()
        altered = false
        return true
    }
    fun fill(color: Int) {
        if (before == null) return
        for (i in colors.indices) if (regions.labels[i] == region && colors[i] != color) {
            colors[i] = color
            altered = true
        }
        refresh()
    }
    fun stroke(ax: Float,ay: Float,bx: Float,by: Float,r: Float,color: Int) {
        if (before == null) return
        val left = max(0,floor(min(ax,bx)-r).toInt())
        val top = max(0,floor(min(ay,by)-r).toInt())
        val right = min(w-1,ceil(max(ax,bx)+r).toInt())
        val bottom = min(h-1,ceil(max(ay,by)+r).toInt())
        if (right < left || bottom < top) return
        val dx = bx-ax
        val dy = by-ay
        val len = dx*dx+dy*dy
        for (y in top..bottom) for (x in left..right) {
            val i = y*w+x
            if (colors[i] == color || (!freeStroke && regions.labels[i] != region)) continue
            val px = x+.5f-ax
            val py = y+.5f-ay
            val t = if (len == 0f) 0f else ((px*dx+py*dy)/len).coerceIn(0f,1f)
            if ((px-t*dx)*(px-t*dx)+(py-t*dy)*(py-t*dy) <= r*r) {
                colors[i] = color
                altered = true
            }
        }
        layer.setPixels(colors,top*w+left,w,left,top,right-left+1,bottom-top+1)
    }
    fun cancel() {
        freeStroke = false
        before?.let { it.copyInto(colors); refresh() }
        before = null
        altered = false
    }
    fun commit(): Boolean {
        freeStroke = false
        val old = before ?: return false
        before = null
        if (!altered) return false
        if (past.size == 6) past.removeFirst()
        past.addLast(old)
        future.clear()
        return true
    }
    fun undo() = swap(past,future)
    fun redo() = swap(future,past)
    private fun swap(from: ArrayDeque<IntArray>,to: ArrayDeque<IntArray>): Boolean {
        if (from.isEmpty()) return false
        to.addLast(colors.copyOf())
        from.removeLast().copyInto(colors)
        refresh()
        return true
    }
}

val outlinePaint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
    xfermode = PorterDuffXfermode(PorterDuff.Mode.MULTIPLY)
}
fun drawLayers(canvas: Canvas, color: Bitmap?, line: Bitmap, target: RectF) {
    if (color == null) canvas.drawBitmap(line,null,target,Paint(Paint.FILTER_BITMAP_FLAG)) else {
        canvas.drawBitmap(color,null,target,Paint(Paint.FILTER_BITMAP_FLAG))
        canvas.drawBitmap(line,null,target,outlinePaint)
    }
}
