package studio.pocket

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.background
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
    BackHandler(onBack = exit)
    val project = library.current
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("sounds",0) }
    var favorites by remember { mutableStateOf(prefs.getStringSet("stars",emptySet()).orEmpty()) }
    var recent by remember { mutableStateOf(prefs.getString("recent","").orEmpty().split('|')) }
    var category by remember { mutableStateOf<String?>(null) }
    var genre by remember { mutableStateOf<String?>(null) }
    var mode by remember { mutableStateOf("All") }
    var query by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val player = remember { Audition() }
    var job by remember { mutableStateOf<Job?>(null) }
    DisposableEffect(Unit) { onDispose { job?.cancel(); player.close() } }
    val importer = rememberLauncherForActivityResult(OpenDocument()) { it?.let(library::importSounds) }
    val export = rememberLauncherForActivityResult(CreateDocument("application/zip")) { it?.let(library::exportSounds) }
    val sounds = remember(project.assets) {
        catalog + project.assets.filter { it.name.endsWith(".wav",true) }.map {
            Sound(it.name,"My WAVs","",null,36,asset = it)
        }
    }
    fun Sound.id() = asset?.hash ?: name
    val results = remember(sounds,query,category,genre,mode,favorites,recent) {
        val matches = sounds.search(query,category,genre)
        when (mode) {
            "Favorites" -> matches.filter { it.id() in favorites }
            "Recent" -> recent.mapNotNull { id -> matches.find { it.id() == id } }
            else -> matches
        }
    }
    var page by remember(query,category,genre,mode) { mutableIntStateOf(0) }
    val last = ((results.size-1)/8).coerceAtLeast(0)
    val at = page.coerceAtMost(last)
    Tools {
        Tool("‹ Instruments",click = exit)
        Text("Sound library", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text(project.arrangement.tracks[row].name,color = Mint)
    }
    OutlinedTextField(query,{ query = it },Modifier.fillMaxWidth(),singleLine = true,
        label = { Text("Search sounds and genres") })
    Tools {
        listOf("All","Favorites","Recent").forEach { value ->
            Tool(if (mode == value) "✓ $value" else value) { mode = value }
        }
        Tool("Import ZIP",!library.busy) { importer.launch(arrayOf("application/zip","application/x-zip-compressed")) }
        Tool("Export WAVs",!library.busy && project.assets.isNotEmpty()) { export.launch("Pocket sounds.zip") }
    }
    Tools {
        Filter("Categories",sounds.map { it.category }.distinct(),category) { category = it }
        Filter("Genres",genres,genre) { genre = it }
        Text("${results.size} sounds",color = Mint)
    }
    Tools {
        Tool("Previous",at > 0) { page = at-1 }
        Text("${at+1} / ${last+1}")
        Tool("Next",at < last) { page = at+1 }
    }
    results.drop(at*8).take(8).forEach { sound ->
        val id = sound.id()
        Row(Modifier.fillMaxWidth().background(Panel,RoundedCornerShape(12.dp)).padding(8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(sound.name,fontWeight = FontWeight.Bold)
                Text(sound.genre.ifEmpty { "Project WAV" },color = Mint,fontSize = 12.sp)
            }
            Tool(if (id in favorites) "★" else "☆") {
                favorites = if (id in favorites) favorites-id else favorites+id
                prefs.edit().putStringSet("stars",favorites).apply()
            }
            Tool("Hear") {
                job?.cancel()
                job = scope.launch {
                    try {
                        player.play(library.previewSound(project,sound),true)
                        recent = (listOf(id)+recent).distinct().take(24)
                        prefs.edit().putString("recent",recent.joinToString("|")).apply()
                    } catch (e: CancellationException) { throw e }
                    catch (e: Exception) { library.message = e.message ?: "Cannot preview this sound" }
                }
            }
            Tool("Load",!library.busy) { library.useSound(sound,row); exit() }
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
