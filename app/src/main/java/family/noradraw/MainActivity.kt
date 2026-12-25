package family.noradraw

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val plum = Color(0xff41314e)
private val paper = Color(0xfffffaf2)
private val grape = Color(0xff674989)
private val themes = linkedMapOf("dragons" to "Dragons", "heroes" to "Pop heroes", "animals" to "Animals", "holidays" to "Holidays", "family" to "Family")
private val palette = listOf("Berry" to 0xffdb507f,"Peach" to 0xfff4ac89,"Sun" to 0xffffcc47,"Leaf" to 0xff60aa73,"Lagoon" to 0xff39b5ad,"Sky" to 0xff62b2ef,"Blue" to 0xff4b68bb,"Violet" to 0xff9165cc,"Cocoa" to 0xff976548,"Ink" to 0xff3b3141,"Cream" to 0xffffe3ba,"Silver" to 0xffaeb8cb)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val book = Book(this)
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(primary=grape,background=paper,onBackground=plum,surface=paper,onSurface=plum)) {
                Surface(Modifier.fillMaxSize(),color=paper) {
                    Box(Modifier.safeDrawingPadding()) { Studio(book) }
                }
            }
        }
    }
}

@Composable
private fun Studio(book: Book) {
    var revision by remember { mutableIntStateOf(0) }
    val pages = remember(revision) { book.pages() }
    val drawings = remember(revision) { book.drawings(pages) }
    var active by rememberSaveable { mutableStateOf<String?>(null) }
    var importing by rememberSaveable { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) importing = uri.toString()
    }
    fun gallery() { active = null; importing = null; revision++ }
    BackHandler(active != null || importing != null) { gallery() }
    val id = active
    val page = pages.firstOrNull { it.id == id?.substringBefore("_") }
    when {
        importing != null -> key(importing) {
            ImportPage(book,Uri.parse(importing),{ gallery() },{ p ->
                revision++
                importing = null
                active = book.newDrawing(p).id
            })
        }
        id != null && page != null -> key(id) { Editor(book,Drawing(id,page),{ gallery() },{ error = it }) }
        else -> Gallery(book,pages,drawings,{ active = it.id },{ picker.launch(arrayOf("image/png","image/jpeg")) })
    }
    error?.let { AlertDialog(onDismissRequest={ error=null },title={ Text("Picture could not be saved") },text={ Text(it) },confirmButton={ TextButton(onClick={error=null}) { Text("Okay") } }) }
}

@Composable
private fun Gallery(book: Book,pages: List<Page>,drawings: List<Drawing>,open: (Drawing)->Unit,add: ()->Unit) {
    var filter by rememberSaveable { mutableStateOf("all") }
    val filtered = pages.filter { filter=="all" || it.theme==filter }
    LazyVerticalGrid(GridCells.Adaptive(150.dp),contentPadding=PaddingValues(16.dp),horizontalArrangement=Arrangement.spacedBy(12.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        item(span={GridItemSpan(maxLineSpan)}) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Text("NoraDraw",Modifier.weight(1f),fontSize=34.sp,fontWeight=FontWeight.Black,color=plum)
                OutlinedButton(onClick=add) { Text("+ Add a page") }
            }
        }
        if (drawings.isNotEmpty()) {
            item(span={GridItemSpan(maxLineSpan)}) { Heading("Continue coloring") }
            item(span={GridItemSpan(maxLineSpan)}) {
                Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                    for (d in drawings.take(1)) Tile(book,d.page,d,Modifier.width(174.dp)) { open(d) }
                    if (drawings.size>1) TextButton(onClick={filter="saved"}) { Text("All my pictures") }
                }
            }
        }
        item(span={GridItemSpan(maxLineSpan)}) {
            Column {
                Heading("My coloring book")
                Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                    val filters = linkedMapOf("all" to "All pages").apply {
                        putAll(themes.filterKeys { theme -> pages.any { it.theme==theme } })
                        if (drawings.isNotEmpty()) put("saved","My pictures")
                    }
                    for ((id,title) in filters) FilterChip(selected=filter==id,onClick={filter=id},label={Text(title)})
                }
            }
        }
        if (filter=="saved") items(drawings,key={it.id}) { d -> Tile(book,d.page,d) { open(d) } }
        else items(filtered,key={it.id}) { p -> Tile(book,p,null) { open(book.newDrawing(p)) } }
    }
}

@Composable private fun Heading(text: String) { Text(text,fontSize=22.sp,fontWeight=FontWeight.Bold,color=plum) }

@Composable
private fun Tile(book: Book,p: Page,d: Drawing?,modifier: Modifier=Modifier,onClick: ()->Unit) {
    val thumbnail by produceState<Bitmap?>(null,p,d) {
        value = withContext(Dispatchers.IO) {
            if (d==null) book.cover(p) else {
                val result = Bitmap.createBitmap(240,240,Bitmap.Config.ARGB_8888)
                val line = book.outline(p)
                val scale = minOf(240f/line.width,240f/line.height)
                val x=(240-line.width*scale)/2; val y=(240-line.height*scale)/2
                Canvas(result).apply { drawColor(android.graphics.Color.WHITE); drawLayers(this,book.readPaint(d),line,RectF(x,y,240-x,240-y)) }
                result
            }
        }
    }
    Column(modifier.clip(RoundedCornerShape(18.dp)).background(Color.White).clickable(onClick=onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).background(Color(0xfff3eee6))) {
            thumbnail?.let { Image(it.asImageBitmap(),null,Modifier.fillMaxSize(),contentScale=ContentScale.Fit) }
        }
        Column(Modifier.padding(12.dp)) {
            Text(p.title,fontWeight=FontWeight.Bold,color=plum)
            Text(if (d!=null) "My picture" else levels.getOrNull(p.level) ?: "Family page",color=grape,fontSize=13.sp)
        }
    }
}

@Composable
private fun Editor(book: Book,d: Drawing,back: ()->Unit,onError: (String)->Unit) {
    var sheet by remember { mutableStateOf<Sheet?>(null) }
    var loadError by remember { mutableStateOf(false) }
    LaunchedEffect(d.id) {
        try { sheet = withContext(Dispatchers.IO) { Sheet(book.outline(d.page),book.readPaint(d)) } }
        catch (e: java.io.IOException) { loadError=true }
        catch (e: IllegalArgumentException) { loadError=true }
    }
    var tool by rememberSaveable { mutableStateOf(Tool.Fill) }
    var color by rememberSaveable { mutableIntStateOf(0) }
    var size by rememberSaveable { mutableIntStateOf(1) }
    var canUndo by remember { mutableStateOf(false) }
    var canRedo by remember { mutableStateOf(false) }
    var paperView by remember { mutableStateOf<PaperView?>(null) }
    var unsaved by remember { mutableStateOf(false) }
    fun save(s: Sheet) {
        canUndo = s.canUndo
        canRedo = s.canRedo
        paperView?.invalidate()
        try { book.save(d,s.layer); unsaved=false }
        catch (e: Exception) { unsaved=true; onError("Your picture is still open. Free some storage, then tap Retry save.") }
    }
    BackHandler(unsaved) { sheet?.let { save(it); if (!unsaved) back() } }
    Column(Modifier.fillMaxSize().padding(8.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically) {
            TextButton(onClick={ if (unsaved) sheet?.let { save(it) }; if (!unsaved) back() }) { Text("‹ Book") }
            Text(d.page.title,Modifier.weight(1f),fontWeight=FontWeight.Bold,maxLines=2)
            if (unsaved) TextButton(onClick={sheet?.let { save(it) }}) { Text("Retry save") }
        }
        val s = sheet
        if (s==null) { Text(if(loadError) "This picture could not be opened." else "Opening picture…"); return@Column }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide = maxWidth>=640.dp && maxWidth>maxHeight
            val controls: @Composable ()->Unit = {
                Column(Modifier.then(if (wide) Modifier.width(230.dp).fillMaxHeight().verticalScroll(rememberScrollState()) else Modifier.fillMaxWidth()).padding(4.dp)) {
                    Row(Modifier.horizontalScroll(rememberScrollState()),verticalAlignment=Alignment.CenterVertically) {
                        for ((mode,label) in listOf(Tool.Fill to "▧ Fill", Tool.Brush to "✎ Brush", Tool.Erase to "◇ Erase")) {
                            FilterChip(selected=tool==mode,onClick={tool=mode},label={Text(label)})
                            Spacer(Modifier.width(4.dp))
                        }
                    }
                    if (tool != Tool.Fill) Row(Modifier.horizontalScroll(rememberScrollState())) {
                        listOf("Fine","Medium","Wide").forEachIndexed { i,name ->
                            FilterChip(selected=size==i,onClick={size=i},label={Text(name)})
                        }
                    }
                    val swatch: @Composable (Int)->Unit = { i ->
                        val (name,value) = palette[i]
                        Box(Modifier.size(46.dp).clickable { color=i; if(tool==Tool.Erase) tool=Tool.Brush }
                            .semantics { contentDescription=name; selected=color==i }.padding(5.dp)
                            .border(if(color==i) 3.dp else 1.dp,if(color==i) plum else Color.LightGray,RoundedCornerShape(12.dp))
                            .padding(4.dp).background(Color(value),RoundedCornerShape(8.dp)))
                    }
                    if (wide) palette.indices.chunked(4).forEach { chunk -> Row { chunk.forEach { swatch(it) } } }
                    else Row(Modifier.horizontalScroll(rememberScrollState())) { palette.indices.forEach { swatch(it) } }
                    Row {
                        TextButton(enabled=canUndo,onClick={ if(s.undo()) save(s) }) { Text("↶ Undo") }
                        TextButton(enabled=canRedo,onClick={ if(s.redo()) save(s) }) { Text("↷ Redo") }
                    }
                }
            }
            val canvas: @Composable (Modifier)->Unit = { modifier ->
                AndroidView(factory={ PaperView(it,s).also { view -> paperView=view } },modifier=modifier.clip(RoundedCornerShape(14.dp)),update={
                    it.tool=tool; it.pigment=Color(palette[color].second).toArgb()
                    it.radius=listOf(.007f,.018f,.04f)[size]*minOf(s.w,s.h)
                    it.finished={save(s)}

                })
            }
            if (wide) Row { canvas(Modifier.weight(1f).fillMaxHeight()); controls() }
            else Column { canvas(Modifier.weight(1f).fillMaxWidth()); controls() }
        }
    }
}

@Composable
private fun ImportPage(book: Book,uri: Uri,back: ()->Unit,added: (Page)->Unit) {
    var photo by remember { mutableStateOf<Bitmap?>(null) }
    var cutoff by rememberSaveable { mutableIntStateOf(160) }
    var slider by remember { mutableFloatStateOf(cutoff.toFloat()) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(uri) {
        try { photo = withContext(Dispatchers.IO) { book.photo(uri) } }
        catch (e: Exception) { error="Couldn’t open this image. Choose another PNG or JPEG." }
    }
    val source=photo
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically) {
            TextButton(onClick=back) { Text("‹ Book") }
            Heading("Add a family page")
        }
        Text("Adjust the outlines, then tap a shape to test its fill.")
        if (error!=null) Text(error!!,color=MaterialTheme.colorScheme.error)
        if (source!=null) key(source,cutoff) {
            val preview by produceState<Sheet?>(null) {
                value=withContext(Dispatchers.Default) { Sheet(cleaned(source,cutoff)) }
            }
            val s=preview
            Box(Modifier.weight(1f).fillMaxWidth(),contentAlignment=Alignment.Center) {
                if(s==null) CircularProgressIndicator() else AndroidView(factory={ PaperView(it,s).apply {
                    pigment=android.graphics.Color.rgb(183,157,229)
                } },modifier=Modifier.fillMaxSize())
            }
            Text("Outline strength")
            Slider(value=slider,onValueChange={slider=it},onValueChangeFinished={ cutoff=slider.toInt() },valueRange=45f..239f)
            Button(enabled=s!=null,onClick={
                if(s!=null) try { added(book.addPage(s.line)) }
                catch(e: Exception) { error="Couldn’t save the page. Check the device’s free space and try again." }
            },modifier=Modifier.align(Alignment.End)) { Text("Add and color") }
        } else if(error==null) CircularProgressIndicator()
    }
}
