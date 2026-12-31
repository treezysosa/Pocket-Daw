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
    var picks by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
    BackHandler { if (building) building=false else exit() }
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
    DisposableEffect(Unit) { onDispose { job?.cancel(); player.close() } }
    fun reset(tab: String) {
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
    val export = rememberLauncherForActivityResult(CreateDocument("application/zip")) { it?.let(library::exportSounds) }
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
    val results = remember(matches,mode,favorites,recent) {
        when (mode) {
            "Favorites" -> matches.filter { it.browserId in favorites }
            "Recent" -> matches.associateBy { it.browserId }.let { byId -> recent.mapNotNull(byId::get) }
            "My WAVs" -> matches.filter { it.asset!=null }
            else -> matches
        }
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
        job?.cancel()
        player.close()
        job = scope.launch {
            try {
                val id=sound.browserId
                val samples=cache.get(id) ?: library.previewSound(project,sound).also { cache.put(id,it) }
                ensureActive()
                player.play(samples,true)
                visit(id)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { library.message=e.message ?: "Cannot preview this sound" }
        }
    }
    var page by rememberSaveable(query,category,genre,folder,mode) { mutableIntStateOf(0) }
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
    if (!building) Tools {
        listOf("All","Favorites","Recent","My WAVs").forEach { value ->
            Tool(if(mode==value) "✓ $value" else value) { reset(value) }
        }
    }
    if (mode=="My WAVs") {
        Tools {
            Tool("Import WAVs",!library.busy) { waves.launch(arrayOf("audio/*")) }
            Tool("Import ZIP",!library.busy) { importer.launch(arrayOf("application/zip","application/x-zip-compressed")) }
            Tool("Export WAVs",!library.busy && folders.isNotEmpty()) { export.launch("Pocket sounds.zip") }
        }
        Tools {
            Filter("Folders",folders,folder) { folder=it }
            if(!building) Tool("Build kit",folders.isNotEmpty()) { picks=emptyList(); building=true }
            else {
                Tool("Load kit (${picks.size})",picks.isNotEmpty() && !library.busy) {
                    val a=project.arrangement
                    val track=a.tracks[row].copy(patch=project.drumKit(picks),frozen="")
                    library.arrange(a.replace(row,track))
                    exit()
                }
                Tool("Cancel") { building=false }
            }
        }
        if(building) Text("Pick up to 16 WAVs in pad order from C2. Load kit replaces this track’s instrument.")
        if(folders.isEmpty()) Text("Import PCM16 WAV files or a ZIP of WAVs to start a kit.")
    }
    Tools {
        if(mode!="My WAVs") {
            Filter("Categories",categories,category) { category=it }
            Filter("Genres",genres,genre) { genre=it }
        }
        Text(if(results.size==1) "1 sound" else "${results.size} sounds",color=Mint)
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
            if(building) {
                val pad=picks.indexOf(id)
                Tool(if(pad<0) "Add" else "Pad ${pad+1}",pad>=0 || picks.size<16) {
                    picks=if(pad<0) picks+id else picks-id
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
