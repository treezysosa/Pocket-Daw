package studio.pocket

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.*

@Composable
internal fun SoundBrowser(library: Library,row: Int,exit: () -> Unit) {
    var building by rememberSaveable { mutableStateOf(false) }
    var picks by rememberSaveable(stateSaver=padSaver) { mutableStateOf(emptyList<Zone>()) }
    var editing by rememberSaveable { mutableStateOf(false) }
    var title by rememberSaveable { mutableStateOf("") }
    var packing by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable { mutableStateOf(listOf<String>()) }
    var alphabetical by rememberSaveable { mutableStateOf(false) }
    BackHandler { when { packing -> packing=false; building -> building=false; else -> exit() } }
    val project = library.current
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("sounds",0) }
    var favorites by remember { mutableStateOf(prefs.getStringSet("stars",emptySet()).orEmpty()) }
    var recent by remember { mutableStateOf(prefs.getString("recent","").orEmpty().split('|')) }
    var category by rememberSaveable { mutableStateOf<String?>(null) }
    var genre by rememberSaveable { mutableStateOf<String?>(null) }
    var folder by rememberSaveable { mutableStateOf<String?>(null) }
    var mode by rememberSaveable { mutableStateOf("All") }
    var query by rememberSaveable { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val player = remember { Audition() }
    var job by remember { mutableStateOf<Job?>(null) }
    var preview by remember { mutableStateOf<Sound?>(null) }
    var loop by remember { mutableStateOf(false) }
    fun stopPreview() {
        job?.cancel()
        player.close()
        preview=null
    }
    val focused=androidx.compose.ui.platform.LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(focused) { if(!focused) stopPreview() }
    DisposableEffect(Unit) { onDispose { job?.cancel(); player.close() } }
    fun reset(tab: String) {
        stopPreview()
        mode=tab
        category=null
        genre=null
        folder=null
        query=""
    }
    val importer = rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if(uri!=null) library.importSounds(uri) { reset("My WAVs") }
    }
    val waves = rememberLauncherForActivityResult(OpenMultipleDocuments()) { uris ->
        if(uris.isNotEmpty()) library.importWaves(uris) { reset("My WAVs") }
    }
    val export = rememberLauncherForActivityResult(CreateDocument("application/zip")) { it?.let { uri -> library.exportSounds(uri) } }
    val packExport = rememberLauncherForActivityResult(CreateDocument("application/zip")) { uri ->
        if(uri!=null) library.exportSounds(uri,selected)
    }
    val sounds = remember(project.assets) {
        catalog + project.assets.filter { it.name.endsWith(".wav",true) }.map {
            Sound(it.name,"My WAVs","",null,36,asset = it)
        }
    }
    val index = remember(sounds) { SoundIndex(sounds) }
    val categories = remember(sounds) { sounds.map { it.category }.distinct() }
    val folders = remember(sounds) { sounds.mapNotNull { it.folder }.distinct().sorted() }
    val matches = remember(index,query,category,genre,folder) {
        index.search(query,category,genre,folder)
    }
    // Keep navigation stable while previews update the recency history.
    val recentOrder = remember(mode) { recent }
    val filtered = remember(matches,mode,favorites,recentOrder) {
        when (mode) {
            "Favorites" -> matches.filter { it.browserId in favorites }
            "Recent" -> matches.associateBy { it.browserId }.let { byId -> recentOrder.mapNotNull(byId::get) }
            "My WAVs" -> matches.filter { it.asset!=null }
            else -> matches
        }
    }
    val results = remember(filtered,alphabetical) {
        if(alphabetical) filtered.sortedBy { it.name.substringAfterLast('/').lowercase() } else filtered
    }
    val cache = remember(project.assets) {
        object : android.util.LruCache<String,ShortArray>(2*1024*1024) {
            override fun sizeOf(key:String,value:ShortArray) = value.size*2
        }
    }
    fun visit(id:String) {
        recent=recent.visited(id)
        prefs.edit().putString("recent",recent.joinToString("|")).apply()
    }
    fun hear(sound:Sound) {
        stopPreview()
        preview=sound
        val next=results.getOrNull(results.indexOf(sound)+1)
        job = scope.launch {
            try {
                val id=sound.browserId
                val samples=cache.get(id) ?: library.previewSound(project,sound).also { cache.put(id,it) }
                ensureActive()
                player.play(samples,true,loop=loop)
                visit(id)
                // Only warm one neighbor after the requested sound has started.
                if(next!=null && cache.get(next.browserId)==null) {
                    delay(160)
                    try {
                        val warm=library.previewSound(project,next)
                        ensureActive()
                        cache.put(next.browserId,warm)
                    } catch(e: CancellationException) { throw e }
                    catch(_: Exception) { /* Report only explicitly requested preview failures. */ }
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { preview=null; library.message=e.message ?: "Cannot preview this sound" }
        }
    }
    var page by rememberSaveable(query,category,genre,folder,mode,alphabetical) { mutableIntStateOf(0) }
    val last = ((results.size-1)/8).coerceAtLeast(0)
    val at = page.coerceAtMost(last)
    Tools {
        Tool("‹ Instruments",click = exit)
        Text("Sound library", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text(project.arrangement.tracks[row].name,color = Mint)
    }
    OutlinedTextField(query,{ query=it },Modifier.fillMaxWidth(),singleLine=true,
        label={ Text("Search sounds and genres") },
        trailingIcon=if(query.isEmpty()) null else ({ TextButton({ query="" }) { Text("Clear") } }))
    if (!building && !packing) Tools {
        listOf("All","Favorites","Recent","My WAVs").forEach { value ->
            Tool(if(mode==value) "✓ $value" else value) { reset(value) }
        }
    }
    preview?.let { current ->
        val pos=results.indexOf(current)
        Tools {
            Tool("Stop preview") { stopPreview() }
            Tool(if(loop) "Loop on" else "Loop off") { loop=!loop; hear(current) }
            Tool("Prev sound",pos>0) { page=(pos-1)/8; hear(results[pos-1]) }
            Tool("Next sound",pos>=0 && pos<results.lastIndex) { page=(pos+1)/8; hear(results[pos+1]) }
            Text(current.name.substringAfterLast('/'),color=Mint)
        }
    }
    if (mode=="My WAVs") {
        if(packing) Tools {
            Tool("Export ZIP (${selected.size})",selected.isNotEmpty() && !library.busy) {
                stopPreview()
                packExport.launch("Selected sounds.zip")
            }
            Tool("Add matches",results.isNotEmpty()) { selected=(selected+results.map { it.browserId }).distinct() }
            Tool("Clear pack",selected.isNotEmpty()) { selected=emptyList() }
            Tool("Done") { packing=false }
        } else {
            Tools {
                Tool("Import WAVs",!library.busy) { waves.launch(arrayOf("audio/*")) }
                Tool("Import ZIP",!library.busy) { importer.launch(arrayOf("application/zip","application/x-zip-compressed")) }
                Tool("Export WAVs",!library.busy && folders.isNotEmpty()) { export.launch("Pocket sounds.zip") }
            }
            Tools {
                Filter("Folders",folders,folder) { folder=it }
                if(!building) {
                    Tool("Build kit",folders.isNotEmpty()) { stopPreview(); picks=emptyList(); title=""; building=true }
                    Tool("New pack",folders.isNotEmpty()) { stopPreview(); selected=emptyList(); packing=true }
                }
                else {
                    Tool("Load kit (${picks.size})",picks.isNotEmpty() && !library.busy && kitNameError(project,title)==null) {
                        library.arrange(project.installKit(row,picks,title))
                        exit()
                    }
                    Tool("Edit pads",picks.isNotEmpty()) { stopPreview(); editing=true }
                    Tool("Cancel") { building=false }
                }
            }
            if(building) {
                Text(kitNameError(project,title) ?: "Add WAVs from C2. Edit pads to preview or name your kit. Load kit replaces this instrument.")
                if(editing && picks.isNotEmpty()) KitEditor(project,picks,title,{ title=it },{ picks=it },{ slot ->
                    job?.cancel()
                    player.close()
                    val kit=project.padKit(picks)
                    job=scope.launch {
                        try {
                            val samples=library.renderPreview(project,kit,Note(0,PPQ,36+slot))
                            ensureActive()
                            player.play(samples,true)
                        } catch(e: CancellationException) { throw e }
                        catch(e: Exception) { library.message=e.message ?: "Cannot preview pad" }
                    }
                }) { job?.cancel(); player.close(); editing=false }
            }
        }
        if(packing) Tools { Filter("Folders",folders,folder) { folder=it } }
        if(folders.isEmpty()) Text("Import PCM16 WAV files or a ZIP of WAVs to start a kit.")
    }
    Tools {
        if(mode!="My WAVs") {
            Filter("Categories",categories,category) { category=it }
            Filter("Genres",genres,genre) { genre=it }
        }
        Text(if(results.size==1) "1 sound" else "${results.size} sounds",color=Mint)
        Tool(if(alphabetical) "✓ A–Z" else "A–Z") { alphabetical=!alphabetical }
        if(category!=null || genre!=null || query.isNotEmpty() || folder!=null)
            Tool("Reset filters") { reset(mode) }
    }
    if(results.isEmpty() && (mode!="My WAVs" || folders.isNotEmpty())) Text(when {
        query.isNotBlank() || category!=null || genre!=null || folder!=null -> "No matches. Reset filters to see more."
        mode=="Favorites" -> "Tap ☆ on a sound to save it here."
        mode=="Recent" -> "Preview or load a sound to see it here."
        else -> "No matches. Try fewer words or reset filters."
    })
    if(last>0) Tools {
        Tool("Previous",at>0) { page=at-1 }
        Text("${at+1} / ${last+1}")
        Tool("Next",at<last) { page=at+1 }
    }
    results.subList(at*8,minOf(results.size,at*8+8)).forEach { sound ->
        val id = sound.browserId
        Row(Modifier.fillMaxWidth().background(Panel,RoundedCornerShape(12.dp)).padding(8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).clickable(onClickLabel="Preview") { hear(sound) }) {
                Text(sound.name.substringAfterLast('/'),fontWeight = FontWeight.Bold)
                Text(sound.folder ?: "${sound.category} · ${sound.genre}",color = Mint,fontSize = 12.sp)
            }
            Tool(if (id in favorites) "★" else "☆") {
                favorites = if (id in favorites) favorites-id else favorites+id
                prefs.edit().putStringSet("stars",favorites).apply()
            }
            Tool("Hear") { hear(sound) }
            if(packing) {
                Tool(if(id in selected) "Remove" else "Include") {
                    selected=if(id in selected) selected-id else selected+id
                }
            } else if(building) {
                val pad=picks.indexOfFirst { it.sample==id }
                Tool(if(pad<0) "Add" else "Pad ${pad+1}",pad>=0 || picks.size<16) {
                    picks=if(pad<0) picks+Zone(sample=id) else picks.filterIndexed { i,_ -> i!=pad }
                }
            } else Tool("Load",!library.busy) {
                library.useSound(sound,row) { visit(id) }
                exit()
            }
        }
    }
}

@Composable
private fun Filter(label: String,values: List<String>,current: String?,select: (String?) -> Unit) {
    var show by remember { mutableStateOf(false) }
    Box {
        Tool(current ?: label) { show = true }
        DropdownMenu(show,{ show = false }) {
            (listOf(null)+values).forEach { value ->
                DropdownMenuItem({ Text(value ?: label) },{ select(value); show = false })
            }
        }
    }
}
