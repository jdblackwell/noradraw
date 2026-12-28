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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val plum = Color(0xff41314e)
private val paper = Color(0xfffffaf2)
private val grape = Color(0xff674989)
private val palePill = Color(0xffefe6f8)
private val mutedPill = Color(0xffe6e0ea)
private val topBarTouch = 52.dp
private val topBarIcon = 28.dp
private val topBarGroup = 112.dp
private val themes = linkedMapOf("dragons" to "Dragons", "heroes" to "Pop heroes", "animals" to "Animals", "holidays" to "Holidays", "family" to "Family",
    "space" to "Space", "ocean" to "Ocean", "fantasy" to "Fantasy")
private const val quickColorCount = 12


class MainActivity : ComponentActivity() {
    private lateinit var audio: StudioAudio

    override fun onResume() { super.onResume(); audio.resume() }
    override fun onPause() { audio.pause(); super.onPause() }
    override fun onDestroy() { audio.release(); super.onDestroy() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        audio = StudioAudio(this)
        volumeControlStream = android.media.AudioManager.STREAM_MUSIC
        val book = Book(this)
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(primary=grape,background=paper,onBackground=plum,surface=paper,onSurface=plum)) {
                Surface(Modifier.fillMaxSize(),color=paper) {
                    Box(Modifier.safeDrawingPadding()) { Studio(book,audio) }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Studio(book: Book,audio: StudioAudio) {
    var soundSettings by rememberSaveable { mutableStateOf(false) }
    var revision by remember { mutableIntStateOf(0) }
    val pages = remember(revision) { book.pages() }
    val drawings = remember(revision) { book.drawings(pages) }
    var active by rememberSaveable { mutableStateOf<String?>(null) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    var browsing by rememberSaveable { mutableStateOf(false) }
    var importing by rememberSaveable { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) importing = uri.toString()
    }
    fun gallery() { active = null; importing = null; browsing = false; revision++ }
    BackHandler(active != null || importing != null || browsing) { gallery() }
    val id = active
    // Saved pictures of a removed template are not in pages, but drawings still knows their page.
    val page = pages.firstOrNull { it.id == id?.substringBefore("_") } ?: drawings.firstOrNull { it.id == id }?.page
    // Background music follows the open coloring page's category (saved pictures of removed templates included).
    // The book, the free-pages browser, and photo import keep the default dreamy synth-pop track.
    val coloring = importing == null && id != null && page != null
    val musicTheme = if (coloring) page?.theme else null
    LaunchedEffect(musicTheme) { audio.setTheme(musicTheme) }
    when {
        importing != null -> key(importing) {
            ImportPage(book,Uri.parse(importing),{ gallery() },{ p ->
                revision++
                importing = null
                active = book.newDrawing(p).id
            })
        }
        id != null && page != null -> key(id) { Editor(book,Drawing(id,page),audio,{ soundSettings=true },{ gallery() },{ error = it }) }
        browsing -> CatalogBrowser(book,pages,{ gallery() }) { p ->
            revision++
            browsing = false
            active = book.newDrawing(p).id
        }
        else -> Gallery(book,pages,drawings,audio,{ soundSettings=true },{ active = it.id },{ choosing = true },{ revision++ })
    }
    if (soundSettings) SoundSettings(audio) { soundSettings=false }
    if (choosing) ModalBottomSheet(onDismissRequest={ choosing=false },containerColor=paper) {
        Column(Modifier.fillMaxWidth().padding(20.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Heading("Add a page")
            Button(onClick={ choosing=false; browsing=true },modifier=Modifier.fillMaxWidth()) { Text("Browse free pages") }
            OutlinedButton(onClick={ choosing=false; picker.launch(arrayOf("image/png","image/jpeg")) },
                modifier=Modifier.fillMaxWidth()) { Text("Import a photo or file") }
        }
    }
    error?.let { AlertDialog(onDismissRequest={ error=null },title={ Text("Picture could not be saved") },text={ Text(it) },confirmButton={ TextButton(onClick={error=null}) { Text("Okay") } }) }
}

@Composable
private fun Gallery(book: Book,pages: List<Page>,drawings: List<Drawing>,audio: StudioAudio,sound: ()->Unit,open: (Drawing)->Unit,add: ()->Unit,changed: ()->Unit) {
    var filter by rememberSaveable { mutableStateOf("all") }
    // A removed template can take its theme chip (or the last saved picture) away; fall back to All pages.
    if (filter=="saved" && drawings.isEmpty() || filter!="all" && filter!="saved" && pages.none { it.theme==filter }) filter = "all"
    val filtered = pages.filter { filter=="all" || it.theme==filter }
    var pendingRemove by remember { mutableStateOf<Page?>(null) }
    pendingRemove?.let { page ->
        AlertDialog(onDismissRequest={ pendingRemove=null },title={ Text("Remove template?") },
            text={ Text("Remove \"${page.title}\" from your pages? Any colored pictures you already made will stay in Continue coloring.") },
            confirmButton={ TextButton(onClick={ book.removeImportedPage(page); pendingRemove=null; changed() }) { Text("Remove") } },
            dismissButton={ TextButton(onClick={ pendingRemove=null }) { Text("Keep") } })
    }
    LazyVerticalGrid(GridCells.Adaptive(150.dp),contentPadding=PaddingValues(16.dp),horizontalArrangement=Arrangement.spacedBy(12.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        item(span={GridItemSpan(maxLineSpan)}) {
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                Text("NoraDraw",Modifier.weight(1f),fontSize=34.sp,fontWeight=FontWeight.Black,color=plum)
                SoundPill(audio.soundOn, { audio.toggleMute() }, sound)
                OutlinedButton(onClick=add) { Text("+ Add a page") }
            }
        }
        if (drawings.isNotEmpty()) {
            item(span={GridItemSpan(maxLineSpan)}) { Heading("Continue coloring") }
            item(span={GridItemSpan(maxLineSpan)}) {
                LazyRow(horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                    items(drawings,key={it.id}) { d -> Tile(book,d.page,d,Modifier.width(174.dp)) { open(d) } }
                }
            }
        }
        item(span={GridItemSpan(maxLineSpan)}) {
            Column {
                Heading("My coloring book")
                Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                    val filters = linkedMapOf("all" to "All pages").apply {
                        for (theme in pages.map { it.theme }.distinct()) {
                            val title = themes[theme] ?: theme.split('-', '_', ' ').filter { it.isNotEmpty() }
                                .joinToString(" ") { word -> word.replaceFirstChar { it.titlecase() } }
                            put(theme,title)
                        }
                        if (drawings.isNotEmpty()) put("saved","My pictures")
                    }
                    for ((id,title) in filters) FilterChip(selected=filter==id,onClick={filter=id},label={Text(title)})
                }
            }
        }
        if (filter=="saved") items(drawings,key={it.id}) { d -> Tile(book,d.page,d) { open(d) } }
        else items(filtered,key={it.id}) { p ->
            Tile(book,p,null,onLongClick=if (book.isImported(p)) ({ pendingRemove = p }) else null) { open(book.newDrawing(p)) }
        }
    }
}

@Composable
private fun CatalogBrowser(book: Book,pages: List<Page>,back: ()->Unit,open: (Page)->Unit) {
    var attempt by remember { mutableIntStateOf(0) }
    var catalog by remember { mutableStateOf<CatalogData?>(null) }
    var failed by remember { mutableStateOf(false) }
    var filter by rememberSaveable { mutableStateOf<String?>(null) }
    var downloading by remember { mutableStateOf<String?>(null) }
    var pageError by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val installed = remember(pages) { pages.associateBy { it.id } }
    LaunchedEffect(attempt) {
        failed = false
        try { catalog = fetchCatalog() }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) { failed = true }
    }
    Column(Modifier.fillMaxSize().padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically) {
            TextButton(onClick=back) { Text("‹ Book") }
            Heading("Free coloring pages")
        }
        val data = catalog
        if (data == null) {
            if (failed) {
                Text("Couldn't load the catalog. Check your internet connection and try again.")
                Button(onClick={ attempt++ }) { Text("Try again") }
            } else CircularProgressIndicator()
            return@Column
        }
        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            FilterChip(selected=filter==null,onClick={filter=null},label={Text("All")})
            for (theme in data.themes) FilterChip(selected=filter==theme.id,onClick={filter=theme.id},label={Text(theme.title)})
        }
        pageError?.let { Text(it,color=MaterialTheme.colorScheme.error) }
        val visible = data.pages.filter { filter==null || it.theme==filter }
        if (visible.isEmpty()) Text("No pages here yet.")
        LazyVerticalGrid(GridCells.Fixed(2),horizontalArrangement=Arrangement.spacedBy(12.dp),
            verticalArrangement=Arrangement.spacedBy(12.dp)) {
            items(visible,key={it.id}) { entry ->
                val local = installed[book.catalogPageId(entry.id)]
                CatalogCard(entry,local!=null,downloading==entry.id,downloading==null) {
                    if (local!=null) open(local) else if (downloading==null) {
                        downloading = entry.id
                        pageError = null
                        scope.launch {
                            try {
                                val bitmap = downloadCatalogBitmap(entry.imageUrl)
                                val page = withContext(Dispatchers.IO) {
                                    book.addCatalogPage(entry.id,entry.title,entry.theme,entry.level,bitmap)
                                }
                                open(page)
                            } catch (e: CancellationException) { throw e }
                            catch (e: Exception) { pageError = "Couldn't add " + entry.title + ". Tap the page to try again." }
                            finally { downloading = null }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CatalogCard(entry: CatalogEntry,added: Boolean,loading: Boolean,enabled: Boolean,choose: ()->Unit) {
    var thumb by remember(entry.thumbUrl) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(entry.thumbUrl) {
        try { thumb = downloadCatalogBitmap(entry.thumbUrl,thumbnail=true) }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) { thumb = null }
    }
    Column(Modifier.clip(RoundedCornerShape(18.dp)).background(Color.White).clickable(enabled=enabled,onClick=choose)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).background(Color(0xfff3eee6)),contentAlignment=Alignment.Center) {
            thumb?.let { Image(it.asImageBitmap(),null,Modifier.fillMaxSize(),contentScale=ContentScale.Fit) }
            if (loading) CircularProgressIndicator()
            if (added) Surface(Modifier.align(Alignment.TopEnd).padding(6.dp),shape=RoundedCornerShape(8.dp),color=paper) {
                Text("Added",Modifier.padding(horizontal=8.dp,vertical=3.dp),color=grape)
            }
        }
        Column(Modifier.padding(12.dp)) {
            Text(entry.title,fontWeight=FontWeight.Bold,color=plum)
            Text(levels.getOrNull(entry.level) ?: "Coloring page",color=grape,fontSize=13.sp)
        }
    }
}

@Composable private fun Heading(text: String) { Text(text,fontSize=22.sp,fontWeight=FontWeight.Bold,color=plum) }

@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun ColoringTopBar(
    title: String,
    soundOn: Boolean,
    unsaved: Boolean,
    onBook: () -> Unit,
    onToggleSound: () -> Unit,
    onSoundSettings: () -> Unit,
    onRetrySave: () -> Unit
) {
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().heightIn(min=topBarTouch)) {
            Row(
                Modifier.align(Alignment.CenterStart).width(topBarGroup),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SoftIconButton("Back to book", painterResource(R.drawable.ic_book), palePill, onClick=onBook)
                SoundPill(soundOn, onToggleSound, onSoundSettings)
            }
            Text(
                title,
                Modifier.align(Alignment.Center).padding(horizontal=topBarGroup + 4.dp).fillMaxWidth().testTag("coloring-title"),
                fontWeight = FontWeight.Bold,
                color = plum,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.align(Alignment.CenterEnd).width(topBarGroup).height(topBarTouch))
        }
        if (unsaved) TextButton(onClick=onRetrySave, modifier=Modifier.align(Alignment.CenterHorizontally)
            .semantics { contentDescription="Retry save" }) { Text("Retry save") }
    }
}

@Composable
private fun SoftIconButton(label: String, icon: Painter, background: Color, enabled: Boolean=true, onClick: () -> Unit) {
    Box(
        Modifier.size(topBarTouch).clip(RoundedCornerShape(16.dp))
            .background(background)
            .clickable(enabled=enabled, role=Role.Button, onClick=onClick)
            .semantics { contentDescription=label }
            .alpha(if (enabled) 1f else 0.38f),
        contentAlignment = Alignment.Center
    ) {
        Image(icon, contentDescription=null, modifier=Modifier.size(topBarIcon))
    }
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun SoundPill(soundOn: Boolean, toggle: () -> Unit, settings: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    val label = if (soundOn) "Sound on" else "Sound off"
    Box(
        Modifier.size(topBarTouch).clip(CircleShape)
            .background(if (soundOn) grape else mutedPill)
            .combinedClickable(
                role = Role.Button,
                onClickLabel = if (soundOn) "Mute sound" else "Unmute sound",
                onLongClickLabel = "Sound settings",
                onLongClick = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); settings() },
                onClick = toggle
            )
            .semantics { contentDescription=label },
        contentAlignment = Alignment.Center
    ) {
        Image(
            painterResource(if (soundOn) R.drawable.ic_sound_on else R.drawable.ic_sound_off),
            contentDescription = null,
            modifier = Modifier.size(topBarIcon),
            colorFilter = if (soundOn) ColorFilter.tint(Color.White) else null
        )
    }
}

@Composable
private fun UndoRedoPill(canUndo: Boolean, canRedo: Boolean, undo: () -> Unit, redo: () -> Unit, modifier: Modifier=Modifier) {
    Row(
        modifier.height(topBarTouch).clip(RoundedCornerShape(50)).background(palePill),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        TwinIconButton("Undo", painterResource(R.drawable.ic_undo), canUndo, undo)
        Box(Modifier.width(1.dp).height(28.dp).background(plum.copy(alpha=.18f)))
        TwinIconButton("Redo", painterResource(R.drawable.ic_redo), canRedo, redo)
    }
}

@Composable
private fun TwinIconButton(label: String, icon: Painter, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(topBarTouch).clickable(enabled=enabled, role=Role.Button, onClick=onClick)
            .semantics { contentDescription=label }
            .alpha(if (enabled) 1f else 0.38f),
        contentAlignment = Alignment.Center
    ) {
        Image(icon, contentDescription=null, modifier=Modifier.size(topBarIcon))
    }
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun Tile(book: Book,p: Page,d: Drawing?,modifier: Modifier=Modifier,onLongClick: (()->Unit)?=null,onClick: ()->Unit) {
    var thumbnail by remember(p,d) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(p,d) {
        thumbnail = withContext(Dispatchers.IO) {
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
    val haptics = LocalHapticFeedback.current
    val clicks = if (onLongClick==null) Modifier.clickable(onClick=onClick) else Modifier.combinedClickable(
        onClickLabel=null,onLongClickLabel="Remove template",onLongClick={ haptics.performHapticFeedback(HapticFeedbackType.LongPress); onLongClick() },onClick=onClick)
    Column(modifier.clip(RoundedCornerShape(18.dp)).background(Color.White).then(clicks)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).background(Color(0xfff3eee6))) {
            thumbnail?.let { Image(it.asImageBitmap(),null,Modifier.fillMaxSize(),contentScale=ContentScale.Fit) }
        }
        Column(Modifier.padding(12.dp)) {
            Text(p.title,fontWeight=FontWeight.Bold,color=plum,maxLines=1,overflow=TextOverflow.Ellipsis)
            Text(if (d!=null) "My picture" else levels.getOrNull(p.level) ?: "Family page",color=grape,fontSize=13.sp)
        }
    }
}

@Composable
private fun Editor(book: Book,d: Drawing,audio: StudioAudio,sound: ()->Unit,back: ()->Unit,onError: (String)->Unit) {
    var sheet by remember { mutableStateOf<Sheet?>(null) }
    var loadError by remember { mutableStateOf(false) }
    LaunchedEffect(d.id) {
        try { sheet = withContext(Dispatchers.IO) { Sheet(book.outline(d.page),book.readPaint(d)) } }
        catch (e: java.io.IOException) { loadError=true }
        catch (e: IllegalArgumentException) { loadError=true }
    }
    var tool by rememberSaveable { mutableStateOf(Tool.Fill) }
    var erasing by rememberSaveable { mutableStateOf(false) }
    var eraseTool by rememberSaveable { mutableStateOf(Tool.Brush) }
    val activeTool = if (erasing) eraseTool else tool
    var color by rememberSaveable { mutableIntStateOf(0) }
    var showCrayons by rememberSaveable { mutableStateOf(false) }
    fun pickColor(index: Int) {
        audio.tick(1.22f)
        color = index
        erasing = false
        showCrayons = false
    }
    if (showCrayons) CrayonBox(color,::pickColor) { showCrayons = false }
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
        ColoringTopBar(
            title = d.page.title,
            soundOn = audio.soundOn,
            unsaved = unsaved,
            onBook = { if (unsaved) sheet?.let { save(it) }; if (!unsaved) back() },
            onToggleSound = { audio.toggleMute() },
            onSoundSettings = sound,
            onRetrySave = { sheet?.let { save(it) } }
        )
        val s = sheet
        if (s==null) { Text(if(loadError) "This picture could not be opened." else "Opening picture…"); return@Column }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide = maxWidth>=640.dp && maxWidth>maxHeight
            val controls: @Composable ()->Unit = {
                Column(Modifier.then(if (wide) Modifier.width(230.dp).fillMaxHeight().verticalScroll(rememberScrollState()) else Modifier.fillMaxWidth()).padding(4.dp)) {
                    Row(Modifier.horizontalScroll(rememberScrollState()),verticalAlignment=Alignment.CenterVertically) {
                        for ((mode,label) in listOf(Tool.Fill to "▧ Fill", Tool.Brush to "✎ Brush", Tool.PaintOver to "✦ Paint over")) {
                            FilterChip(selected=!erasing && tool==mode,onClick={erasing=false; tool=mode},label={Text(label)})
                            Spacer(Modifier.width(4.dp))
                        }
                        FilterChip(selected=erasing,onClick={erasing=true},label={Text("◇ Erase")})
                    }
                    if (erasing) Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(4.dp),verticalAlignment=Alignment.CenterVertically) {
                        for ((mode,label) in listOf(Tool.Fill to "▧ Fill", Tool.Brush to "✎ Brush", Tool.PaintOver to "✦ Paint over")) {
                            FilterChip(selected=eraseTool==mode,onClick={eraseTool=mode},label={Text(label)})
                        }
                    }
                    if (activeTool != Tool.Fill) Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                        listOf("Fine","Medium","Wide").forEachIndexed { i,name ->
                            FilterChip(selected=size==i,onClick={size=i},modifier=Modifier.semantics { contentDescription=name },label={
                                Box(Modifier.size(28.dp),contentAlignment=Alignment.Center) {
                                    Box(Modifier.size(listOf(8.dp,14.dp,22.dp)[i])
                                        .background(if (erasing) Color.White else Color(crayonPalette[color].argb),CircleShape)
                                        .border(if (erasing) 1.5.dp else 1.dp,if (erasing) plum else plum.copy(alpha=.35f),CircleShape))
                                }
                            })
                        }
                    }
                    QuickTray(color,wide,::pickColor) { showCrayons = true }
                    Spacer(Modifier.height(8.dp))
                    Box(Modifier.fillMaxWidth(), contentAlignment=Alignment.Center) {
                        UndoRedoPill(
                            canUndo, canRedo,
                            { sheet?.let { if (it.undo()) save(it) } },
                            { sheet?.let { if (it.redo()) save(it) } },
                            Modifier.width(topBarGroup).testTag("undo-redo")
                        )
                    }
                }
            }
            val canvas: @Composable (Modifier)->Unit = { modifier ->
                AndroidView(factory={ PaperView(it,s).also { view -> paperView=view } },modifier=modifier.clip(RoundedCornerShape(14.dp)).testTag("coloring-paper"),update={
                    it.tool=activeTool; it.erasing=erasing; it.pigment=Color(crayonPalette[color].argb).toArgb()
                    it.radius=listOf(.007f,.018f,.04f)[size]*minOf(s.w,s.h)
                    it.finished={ save(s); audio.tick(0.88f) }

                })
            }
            if (wide) Row { canvas(Modifier.weight(1f).fillMaxHeight()); controls() }
            else Column { canvas(Modifier.weight(1f).fillMaxWidth()); controls() }
        }
    }
}

@Composable
private fun CrayonSwatch(index: Int, active: Int, pick: (Int)->Unit) {
    val crayon = crayonPalette[index]
    val isSelected = index == active
    val shape = RoundedCornerShape(12.dp)
    Box(Modifier.size(48.dp).clip(shape).clickable(role=Role.Button) { pick(index) }
        .semantics { contentDescription=crayon.name; selected=isSelected }
        .padding(4.dp).background(Color(crayon.argb),shape)
        .border(if (isSelected) 3.dp else 1.dp,if (isSelected) plum else plum.copy(alpha=.35f),shape))
}

@Composable
private fun CrayonBoxButton(open: ()->Unit) {
    val shape = RoundedCornerShape(12.dp)
    Box(Modifier.size(48.dp).clip(shape).clickable(role=Role.Button,onClick=open)
        .semantics { contentDescription="Crayon box" }
        .background(Color(0xFFFFF4DC),shape)
        .border(1.dp,plum.copy(alpha=.35f),shape),
        contentAlignment=Alignment.Center) {
        CrayonBoxIcon(Modifier.size(36.dp))
    }
}

@Composable
private fun CrayonBoxIcon(modifier: Modifier=Modifier) {
    androidx.compose.foundation.Canvas(modifier) {
        val sx = size.width / 40f
        val sy = size.height / 40f
        fun px(v: Float) = v * sx
        fun py(v: Float) = v * sy
        data class Stick(val left: Float, val tip: Float, val body: Color, val tipColor: Color)
        val sticks = listOf(
            Stick(3.2f, 7.2f, Color(0xFFDB507F), Color(0xFFC43D6A)),
            Stick(10.0f, 4.4f, Color(0xFFFFCC47), Color(0xFFE0B02A)),
            Stick(16.8f, 6.0f, Color(0xFF60AA73), Color(0xFF3E8A54)),
            Stick(23.6f, 3.2f, Color(0xFF62B2EF), Color(0xFF3A8FCB)),
            Stick(30.4f, 5.2f, Color(0xFF9165CC), Color(0xFF7048B0))
        )
        val crayonW = 6.4f
        for (s in sticks) {
            val left = px(s.left)
            val width = px(crayonW)
            val tipY = py(s.tip)
            val bodyTop = py(s.tip + 5.4f)
            val bodyBottom = py(22.5f)
            val tip = Path().apply {
                moveTo(left + width / 2f, tipY)
                lineTo(left + width, bodyTop)
                lineTo(left, bodyTop)
                close()
            }
            drawPath(tip, s.tipColor)
            drawRoundRect(s.body, Offset(left, bodyTop - py(0.6f)), Size(width, bodyBottom - bodyTop + py(0.6f)),
                CornerRadius(px(1.1f), py(1.1f)))
            drawRoundRect(Color.White.copy(alpha=.55f), Offset(left + px(0.7f), bodyTop + py(1.6f)),
                Size(width - px(1.4f), py(2.1f)), CornerRadius(px(0.6f), py(0.6f)))
        }
        val boxLeft = px(1.6f)
        val boxTop = py(16.4f)
        val boxWidth = px(36.8f)
        val boxHeight = py(21.2f)
        val boxRadius = CornerRadius(px(3.2f), py(3.2f))
        drawRoundRect(Color(0xFFE8B45A), Offset(boxLeft, boxTop), Size(boxWidth, boxHeight), boxRadius)
        drawRoundRect(Color(0xFFF6D48A), Offset(boxLeft + px(1.5f), boxTop + py(3.4f)),
            Size(boxWidth - px(3f), boxHeight - py(5f)), CornerRadius(px(2.2f), py(2.2f)))
        drawRoundRect(Color(0xFFD49A3E), Offset(boxLeft, boxTop), Size(boxWidth, py(4.2f)),
            CornerRadius(px(3.2f), py(3.2f)))
        val stripeY = boxTop + py(9.2f)
        val stripeH = py(4.4f)
        val stripeColors = listOf(Color(0xFFDB507F), Color(0xFFFFCC47), Color(0xFF60AA73), Color(0xFF62B2EF), Color(0xFF9165CC))
        val stripeW = (boxWidth - px(6f)) / stripeColors.size
        stripeColors.forEachIndexed { i, c ->
            drawRect(c, Offset(boxLeft + px(3f) + stripeW * i, stripeY), Size(stripeW + 0.5f, stripeH))
        }
        drawRoundRect(plum.copy(alpha=.55f), Offset(boxLeft, boxTop), Size(boxWidth, boxHeight), boxRadius,
            style=Stroke(width=px(1.15f)))
    }
}

@Composable
private fun QuickTray(color: Int, wide: Boolean, pick: (Int)->Unit, open: ()->Unit) {
    val quick = 0 until quickColorCount
    if (wide) {
        val tray = if (color >= quickColorCount) listOf(color) + quick else quick.toList()
        Column(Modifier.testTag("color-swatches")) {
            tray.chunked(4).forEach { row -> Row { row.forEach { CrayonSwatch(it,color,pick) } } }
            Spacer(Modifier.height(4.dp))
            CrayonBoxButton(open)
        }
    } else Row(Modifier.testTag("color-swatches"), verticalAlignment=Alignment.CenterVertically) {
        if (color >= quickColorCount) CrayonSwatch(color,color,pick)
        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState())) {
            quick.forEach { CrayonSwatch(it,color,pick) }
        }
        CrayonBoxButton(open)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CrayonBox(color: Int, pick: (Int)->Unit, close: ()->Unit) {
    val groups = remember { crayonPalette.indices.groupBy { crayonPalette[it].group } }
    val active = crayonPalette[color]
    ModalBottomSheet(onDismissRequest=close,containerColor=paper,
        sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true)) {
        Column(Modifier.fillMaxWidth().padding(horizontal=20.dp)) {
            Heading("Crayon box")
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                val dot = RoundedCornerShape(50)
                Box(Modifier.size(18.dp).background(Color(active.argb),dot).border(1.dp,plum.copy(alpha=.35f),dot))
                Text(active.name,color=plum)
            }
            LazyVerticalGrid(GridCells.Adaptive(52.dp),contentPadding=PaddingValues(bottom=16.dp)) {
                groups.forEach { (name,indices) ->
                    item(span={ GridItemSpan(maxLineSpan) }) {
                        Text(name,Modifier.padding(top=12.dp,bottom=4.dp).semantics { heading() },
                            fontWeight=FontWeight.Bold,color=plum)
                    }
                    items(indices,key={ it }) { index -> CrayonSwatch(index,color,pick) }
                }
            }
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

@Composable
private fun SoundSettings(audio: StudioAudio, close: ()->Unit) {
    AlertDialog(onDismissRequest=close, title={ Text("Sound") }, text={
        Column {
            SoundOption("Background music", audio.musicEnabled, audio::setMusic)
            SoundOption("Sound effects", audio.effectsEnabled, audio::setEffects)
        }
    }, confirmButton={ TextButton(onClick=close) { Text("Done") } })
}

@Composable
private fun SoundOption(label: String, enabled: Boolean, change: (Boolean)->Unit) {
    Row(Modifier.fillMaxWidth().toggleable(enabled, role=Role.Switch, onValueChange=change)
        .padding(vertical=6.dp), verticalAlignment=Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked=enabled, onCheckedChange=null)
    }
}
