package family.noradraw

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

data class CatalogTheme(val id: String,val title: String)
data class CatalogEntry(val id: String,val title: String,val theme: String,val level: Int,val imageUrl: String,val thumbUrl: String)
data class CatalogData(val themes: List<CatalogTheme>,val pages: List<CatalogEntry>)

private val catalogBase = URL("https://noradraw-catalog.pages.dev/")

fun parseCatalog(json: String): CatalogData {
    val manifest = JSONObject(json)
    require(manifest.getInt("version") == 1)
    fun asset(path: String): String = URL(catalogBase,path).also {
        require(it.protocol == "https" && it.authority == catalogBase.authority)
    }.toExternalForm()
    val themes = manifest.getJSONArray("themes")
    val pages = manifest.getJSONArray("pages")
    return CatalogData(List(themes.length()) {
        val item = themes.getJSONObject(it)
        CatalogTheme(item.getString("id"),item.getString("title"))
    },List(pages.length()) {
        val item = pages.getJSONObject(it)
        CatalogEntry(item.getString("id"),item.getString("title"),item.getString("theme"),
            item.getInt("level"),asset(item.getString("image")),asset(item.getString("thumb")))
    })
}

private fun fetchBytes(url: URL,limit: Int): ByteArray {
    val connection = (url.openConnection() as HttpURLConnection).apply {
        connectTimeout = 10_000
        readTimeout = 10_000
        instanceFollowRedirects = false
    }
    try {
        if (connection.responseCode !in 200..299) throw IOException("Catalog request failed")
        return connection.inputStream.use { input ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                if (output.size() + count > limit) throw IOException("Catalog file is too large")
                output.write(buffer,0,count)
            }
            output.toByteArray()
        }
    } finally { connection.disconnect() }
}

suspend fun fetchCatalog(): CatalogData = withContext(Dispatchers.IO) {
    parseCatalog(fetchBytes(URL(catalogBase,"catalog.json"),2*1024*1024).toString(Charsets.UTF_8))
}

suspend fun downloadCatalogBitmap(url: String, thumbnail: Boolean = false): Bitmap = withContext(Dispatchers.IO) {
    val bytes = fetchBytes(URL(url),8*1024*1024)
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes,0,bytes.size,options)
    require(options.outWidth > 0 && options.outHeight > 0 && options.outMimeType == "image/png")
    // Keep the editor's per-pixel region and undo buffers within a phone-sized memory budget.
    options.inJustDecodeBounds = false
    options.inSampleSize = 1
    val maxDimension = if (thumbnail) 384 else 1280
    while (maxOf(options.outWidth,options.outHeight)/options.inSampleSize > maxDimension) options.inSampleSize *= 2
    val bitmap = requireNotNull(BitmapFactory.decodeByteArray(bytes,0,bytes.size,options))
    if (thumbnail || !bitmap.hasAlpha()) bitmap else {
        // The coloring engine expects white paper, including behind transparent line art.
        Bitmap.createBitmap(bitmap.width,bitmap.height,Bitmap.Config.ARGB_8888).also { paper ->
            Canvas(paper).apply { drawColor(Color.WHITE); drawBitmap(bitmap,0f,0f,null) }
        }
    }
}
