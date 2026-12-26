package family.noradraw

import android.content.Context
import android.graphics.*
import android.net.Uri
import android.util.AtomicFile
import androidx.exifinterface.media.ExifInterface
import org.json.JSONObject
import org.json.JSONArray
import java.io.File
import java.io.FileOutputStream
import java.net.URLEncoder
import java.util.UUID
import kotlin.math.*

data class Page(val id: String, val title: String, val theme: String, val level: Int)
data class Drawing(val id: String, val page: Page)
val levels = listOf("Quick Color", "Explore", "Zoom In")

class Book(private val context: Context) {
    private val assets = context.assets
    private val imports = File(context.filesDir, "pages").apply { mkdirs() }
    private val gallery = File(context.filesDir, "pictures").apply { mkdirs() }
    private val archived = File(context.filesDir, "archived-pages").apply { mkdirs() }

    private val metadata = AtomicFile(File(imports,"catalog-meta.json"))
    private val archivedMetadata = AtomicFile(File(archived,"meta.json"))
    private companion object { val catalogLock = Any() }

    private fun readPages(json: JSONArray) = List(json.length()) {
        val row = json.getJSONObject(it)
        Page(row.getString("id"),row.getString("title"),row.getString("theme"),row.getInt("level"))
    }

    private fun catalogPages(): List<Page> = synchronized(catalogLock) {
        if (!metadata.baseFile.exists() && !File(metadata.baseFile.path+".bak").exists()) emptyList()
        else metadata.openRead().bufferedReader().use { readPages(JSONArray(it.readText())) }
            .filter { localFile(it).isFile }
    }

    fun pages(): List<Page> {
        val builtin = assets.open("pages/catalog.json").bufferedReader().use { readPages(JSONArray(it.readText())) }
        val family = imports.listFiles().orEmpty().filter { it.extension == "png" && it.name.startsWith("family-") }
            .sortedByDescending { it.lastModified() }.map {
                Page(it.nameWithoutExtension,"Family page " + it.nameWithoutExtension.substringAfter('-'),"family",-1)
            }
        return builtin + family + catalogPages()
    }

    private fun localFile(page: Page) = File(imports,page.id+".png")
    private fun archivedFile(page: Page) = File(archived,page.id+".png")
    private fun present(file: File) = file.isFile || File(file.path+".bak").exists()
    private fun decode(file: File) = AtomicFile(file).openRead().use { requireNotNull(BitmapFactory.decodeStream(it)) }
    private fun image(page: Page,variant: String): Bitmap {
        val file = localFile(page)
        val kept = archivedFile(page)
        return if (present(file)) decode(file)
        else if (present(kept)) decode(kept)
        else assets.open("pages/${page.id}-$variant.png").use { requireNotNull(BitmapFactory.decodeStream(it)) }
    }
    fun outline(page: Page) = image(page,"line")
    fun cover(page: Page) = image(page,"cover")

    fun catalogPageId(id: String) = "cat-" + URLEncoder.encode(id,"UTF-8").replace("_","%5F")
    fun hasCatalogPage(catalogId: String) = catalogPages().any { it.id == catalogPageId(catalogId) }

    fun addCatalogPage(id: String,title: String,theme: String,level: Int,outline: Bitmap): Page = synchronized(catalogLock) {
        val installed = catalogPages()
        val page = Page(catalogPageId(id),title,theme,level)
        installed.firstOrNull { it.id == page.id }?.let { return@synchronized it }
        write(localFile(page),outline)
        // A removed page that was kept for its drawings is active again, so drop the archived copy.
        forgetArchived(page)
        // Metadata publishes the page only after its PNG is complete. A retry replaces an orphan PNG.
        val rows = JSONArray()
        for (p in installed + page) rows.put(JSONObject().put("id",p.id).put("title",p.title)
            .put("theme",p.theme).put("level",p.level))
        writeAtomic(metadata) { it.write(rows.toString().toByteArray(Charsets.UTF_8)) }
        page
    }

    fun drawings(pages: List<Page>): List<Drawing> {
        // Removed templates that still have drawings stay resolvable; a re-imported page wins over its archived copy.
        val byId = (archivedPages() + pages).associateBy { it.id }
        // Android 8 AtomicFile can leave only a .bak after an interrupted save.
        return gallery.listFiles().orEmpty()
            .filter { it.name.endsWith(".png") || it.name.endsWith(".png.bak") }
            .sortedByDescending { it.lastModified() }
            .map { File(gallery,it.name.removeSuffix(".bak")) }.distinct().mapNotNull {
            byId[it.name.substringBefore("_")]?.let { p -> Drawing(it.nameWithoutExtension, p) }
        }
    }

    fun newDrawing(page: Page) = Drawing(page.id + "_" + UUID.randomUUID(), page)
    private fun file(d: Drawing) = File(gallery, d.id + ".png")
    fun readPaint(d: Drawing): Bitmap? {
        val file = file(d)
        if (!file.exists() && !File(file.path + ".bak").exists()) return null
        return AtomicFile(file).openRead().use { requireNotNull(BitmapFactory.decodeStream(it)) }
    }

    fun save(d: Drawing, paint: Bitmap) = write(file(d), paint)

    private fun write(file: File, bitmap: Bitmap) = writeAtomic(AtomicFile(file)) {
        check(bitmap.compress(Bitmap.CompressFormat.PNG,100,it))
    }

    private fun writeAtomic(atomic: AtomicFile,write: (FileOutputStream)->Unit) {
        val stream = atomic.startWrite()
        try {
            write(stream)
            atomic.finishWrite(stream)
        } catch (error: Throwable) {
            atomic.failWrite(stream)
            throw error
        }
    }

    fun addPage(outline: Bitmap): Page = synchronized(catalogLock) {
        // Count archived family pages and saved drawings too, so a removed family-N id is never handed out again.
        val names = imports.listFiles().orEmpty().map { it.name } + archived.listFiles().orEmpty().map { it.name } +
            gallery.listFiles().orEmpty().map { it.name.substringBefore("_") }
        val next = 1 + (names.mapNotNull { it.removeSuffix(".bak").removeSuffix(".png").removePrefix("family-").toIntOrNull() }.maxOrNull() ?: 0)
        val page = Page("family-$next", "Family page $next", "family", -1)
        write(File(imports,page.id+".png"),outline)
        page
    }

    /** Imported templates (catalog downloads and family pages) can be removed; built-in asset pages cannot. */
    fun isImported(page: Page) = page.id.startsWith("cat-") || page.id.startsWith("family-")

    private fun archivedPages(): List<Page> = synchronized(catalogLock) { readArchived() }

    private fun readArchived(): List<Page> =
        if (!archivedMetadata.baseFile.exists() && !File(archivedMetadata.baseFile.path+".bak").exists()) emptyList()
        else archivedMetadata.openRead().bufferedReader().use { readPages(JSONArray(it.readText())) }
            .filter { present(archivedFile(it)) }

    private fun writeArchived(pages: List<Page>) {
        val rows = JSONArray()
        for (p in pages.distinctBy { it.id }) rows.put(JSONObject().put("id",p.id).put("title",p.title)
            .put("theme",p.theme).put("level",p.level))
        writeAtomic(archivedMetadata) { it.write(rows.toString().toByteArray(Charsets.UTF_8)) }
    }

    private fun forgetArchived(page: Page) {
        val kept = readArchived()
        if (kept.any { it.id == page.id }) writeArchived(kept.filter { it.id != page.id })
        archivedFile(page).delete()
        File(archivedFile(page).path+".bak").delete()
    }

    private fun hasDrawing(page: Page) = gallery.listFiles().orEmpty().any {
        it.name.startsWith(page.id + "_") && (it.name.endsWith(".png") || it.name.endsWith(".png.bak"))
    }

    /**
     * Removes an imported template from the book. Colored pictures made from it stay in "Continue coloring":
     * when any saved drawing uses the page, its outline is kept in archived-pages so those drawings still open.
     */
    fun removeImportedPage(page: Page): Boolean = synchronized(catalogLock) {
        if (!isImported(page)) return@synchronized false
        val source = localFile(page)
        if (hasDrawing(page) && present(source)) {
            val bytes = AtomicFile(source).openRead().use { it.readBytes() }
            writeAtomic(AtomicFile(archivedFile(page))) { it.write(bytes) }
            writeArchived(readArchived().filter { it.id != page.id } + page)
        }
        if (page.id.startsWith("cat-")) {
            val remaining = catalogPages().filter { it.id != page.id }
            val rows = JSONArray()
            for (p in remaining) rows.put(JSONObject().put("id",p.id).put("title",p.title)
                .put("theme",p.theme).put("level",p.level))
            writeAtomic(metadata) { it.write(rows.toString().toByteArray(Charsets.UTF_8)) }
        }
        source.delete()
        File(source.path+".bak").delete()
        true
    }

    fun photo(uri: Uri): Bitmap {
        val resolver = context.contentResolver
        fun <T> read(block: (java.io.InputStream) -> T) = requireNotNull(resolver.openInputStream(uri)).use(block)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        read { BitmapFactory.decodeStream(it, null, bounds) }
        require(bounds.outWidth > 0 && bounds.outHeight > 0) { "Choose a readable picture." }
        var sample = 1
        while (max(bounds.outWidth,bounds.outHeight).toLong() / sample > 2048) sample *= 2
        val image = read { requireNotNull(BitmapFactory.decodeStream(it,null,BitmapFactory.Options().apply { inSampleSize = sample })) }
        val exif = read { ExifInterface(it) }
        val matrix = Matrix().apply {
            if (exif.isFlipped) setScale(-1f,1f)
            postRotate(exif.rotationDegrees.toFloat())
        }
        val scale = min(1f, 896f / max(image.width,image.height))
        matrix.postScale(scale, scale)
        return Bitmap.createBitmap(image,0,0,image.width,image.height,matrix,true)
    }
}

fun cleaned(photo: Bitmap, cutoff: Int): Bitmap {
    val pixels = IntArray(photo.width * photo.height)
    photo.getPixels(pixels,0,photo.width,0,0,photo.width,photo.height)
    for (i in pixels.indices) {
        val c = pixels[i]
        val gray = (Color.red(c)*30 + Color.green(c)*59 + Color.blue(c)*11)/100
        val intensity = 255 - (255-gray)*Color.alpha(c)/255
        pixels[i] = if (intensity < cutoff) Color.rgb(47,41,53) else Color.WHITE
    }
    return Bitmap.createBitmap(pixels,photo.width,photo.height,Bitmap.Config.ARGB_8888)
}
