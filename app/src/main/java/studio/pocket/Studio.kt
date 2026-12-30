package studio.pocket

import android.os.SystemClock
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

internal val Mint = Color(0xFF69F5C3)
internal val Ink = Color(0xFF0D1016)
internal val Panel = Color(0xFF1B202A)
private val Mist = Color(0xFFB4BDCC)
private val Lilac = Color(0xFFC7B5FF)
private val Corners = RoundedCornerShape(18.dp)

@Composable
internal fun Studio(rate: Int, held: Boolean, toggle: (Int) -> Unit, stop: () -> Unit, library: Library, streamOpen: () -> Boolean) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    var advanced by rememberSaveable { mutableStateOf(false) }
    val project = library.current
    library.performance?.let { PerformPanel(library,it,rate,{toggle(project.bpm)},stop); return }
    library.waveEditor?.let { session ->
        SampleEditor(library,session)
        return
    }
    var recorder by rememberSaveable(project.id) { mutableStateOf(false) }
    if (recorder) {
        RecordPanel(library) { recorder=false }
        return
    }
    val (_, bpm, beats, volume, mute) = project
    var frame by remember(rate) { mutableLongStateOf(0) }
    var musicalTick by remember(rate) { mutableLongStateOf(0) }
    var disconnected by remember { mutableStateOf(false) }
    val open = rate > 0
    val level = if (mute) 0 else volume
    LaunchedEffect(level, beats) { NativeEngine.configure(beats, level) }
    LaunchedEffect(rate) {
        while (rate > 0 && streamOpen()) {
            if (NativeEngine.info(0) < 0) {
                disconnected = true
                stop()
                break
            }
            frame = NativeEngine.position()
            musicalTick=NativeEngine.songTick()
            delay(40)
        }
    }
    val beat = if (open) musicalTick.toDouble() / PPQ else 0.0
    val displayedTempo=project.arrangement.automation.find { it.target==TEMPO_LANE }?.at(musicalTick.coerceAtMost(MAX_TICK.toLong()).toInt(),bpm) ?: bpm
    val rack = project.arrangement.rack
    LaunchedEffect(open,project.arrangement) { if (open) project.arrangement.publishMixer() }
    LaunchedEffect(open, project.arrangement.effects) {
        if (open) project.arrangement.effects.publish()
    }
    LaunchedEffect(rate, rack) {
        if (open) library.refreshRack(rack)
    }
    val names = listOf("Home", "Mixer", "Settings", "Projects", "Playlist", "Rack")
    val icons = listOf(Icons.Default.Home, Icons.Default.List, Icons.Default.Settings, Icons.Default.Menu, Icons.Default.Edit)
    BoxWithConstraints(Modifier.safeDrawingPadding().fillMaxSize()) {
        val rail = maxWidth >= 600.dp || maxHeight < 450.dp
        val dual = maxWidth >= 760.dp
        Row {
            if (rail) {
                Column(Modifier.fillMaxHeight().width(86.dp).background(Panel)
                    .verticalScroll(rememberScrollState()).padding(vertical = 12.dp)) {
                    names.forEachIndexed { i, name ->
                        NavigationRailItem(page == i, { page = i },
                            icon = { if (i == 5) RackIcon() else Icon(icons[i], null) }, label = { Text(name, fontSize = 11.sp, maxLines = 1) },
                            colors = NavigationRailItemDefaults.colors(indicatorColor = Mint, selectedIconColor = Ink))
                    }
                }
            }
            Column(Modifier.weight(1f).fillMaxHeight()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).heightIn(min = 56.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        listOf(10, 22, 30, 17, 9).forEach {
                            Box(Modifier.size(4.dp, it.dp).background(Mint, Corners))
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f).clickable { page = 3 }) {
                        Text(stringResource(R.string.app_name), fontSize = 12.sp, color = Mist)
                        Text(project.name, fontWeight = FontWeight.Bold, fontSize = 17.sp,
                            maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    }
                    TextButton({ advanced = !advanced }) {
                        Text(if (advanced) "Advanced" else "Simple")
                    }
                }
                Row(Modifier.fillMaxWidth().background(Panel).padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text("BAR  /  BEAT", color = Mist, fontSize = 11.sp, letterSpacing = 1.sp)
                        Text("%03d · %02d".format(beat.toLong() / beats + 1, beat.toLong() % beats + 1),
                            fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    }
                    if (dual) Text("$displayedTempo BPM    $beats/4    ", color = Mist)
                    FilledIconButton({ library.edit(project.copy(mute = !mute)) }, Modifier.size(48.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = if (mute) Ink else Lilac, contentColor = if (mute) Mist else Ink)) {
                        Icon(if (mute) Icons.Default.Close else Icons.Default.Notifications,
                            if (mute) "Unmute metronome" else "Mute metronome")
                    }
                    FilledIconButton({ recorder=true },Modifier.size(48.dp),enabled=!open,
                        colors=IconButtonDefaults.filledIconButtonColors(containerColor=Ink)) {
                        Box(Modifier.size(20.dp).background(Color(0xFFFF647C),androidx.compose.foundation.shape.CircleShape)
                            .semantics { contentDescription="Record" })
                    }
                    FilledIconButton(stop, Modifier.size(48.dp), enabled = open,
                        colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color(0xFF353C49))) {
                        Box(Modifier.size(16.dp).background(Mist, RoundedCornerShape(3.dp))
                            .semantics { contentDescription = "Stop" })
                    }
                    FilledIconButton({
                        disconnected = false
                        NativeEngine.configure(beats, level)
                        toggle(bpm)
                    }, Modifier.size(52.dp)) {
                        if (!open || held) Icon(Icons.Default.PlayArrow, if (held) "Resume" else "Play", Modifier.size(32.dp))
                        else Text("Ⅱ", Modifier.semantics { contentDescription = "Pause" }, fontWeight = FontWeight.Black, fontSize = 22.sp)
                    }
                }
                if (rate < 0 || disconnected) Text("Audio unavailable. Check the output and press Play to retry.",
                    Modifier.padding(12.dp), color = Color(0xFFFFA69D))
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(key(page, project.id) { rememberScrollState() })
                    .padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    when (page) {
                        5 -> key(project.id) { ChannelRack(library, beat, open) { page = 4 } }
                        3 -> Projects(library, stop)
                        4 -> key(project.id) { Playlist(library, beat, open) }
                        0 -> {
                            Tools {
                                Text("Metronome", fontSize = 26.sp, fontWeight = FontWeight.Bold)
                                Tool("Perform",!open) { library.performance=Performance(library) }
                            }
                            val pulse = @Composable { Pulse(beat, beats, open, held, bpm) }
                            val tempo = @Composable { TempoPanel(bpm, beats, !open, { library.edit(project.copy(bpm = it)) }, { library.edit(project.copy(beats = it)) }) }
                            if (dual) Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                Box(Modifier.weight(1f)) { pulse() }
                                Box(Modifier.weight(1f)) { tempo() }
                            } else {
                                pulse()
                                tempo()
                            }
                        }
                        1 -> {
                            var showFx by rememberSaveable { mutableStateOf(false) }
                            var console by rememberSaveable { mutableStateOf(false) }
                            var automation by rememberSaveable { mutableStateOf(false) }
                            var mastering by rememberSaveable { mutableStateOf(false) }
                            if(mastering) key(project.id) { MasterPanel(library,rate) { mastering=false } } else
                            if(automation) key(project.id) { AutomationPanel(library,open,held,beat) { automation=false } } else
                            if (console) key(project.id) { ConsolePanel(library,open) { console=false } } else if (showFx) EffectsPanel(library,open) { showFx = false } else {
                            Tools {
                                Text("Mixer", fontSize = 26.sp, fontWeight = FontWeight.Bold)
                                Tool("Effects") { showFx = true }
                                Tool("Channels") { console=true }
                                Tool("Automation") { automation=true }
                                Tool("Mastering") { mastering=true }
                            }
                            Block {
                                Label("METRONOME   /   STEREO")
                                Text("$volume%", fontSize = 36.sp)
                                Slider(volume.toFloat(), { library.edit(project.copy(volume = it.roundToInt())) }, valueRange = 0f..100f)
                                Button({ library.edit(project.copy(mute = !mute)) }) { Text(if (mute) "Unmute" else "Mute") }
                            }
                            RackMixer(library)
                            }
                        }
                        2 -> {
                            var plugins by rememberSaveable { mutableStateOf(false) }
                            if(plugins) key(project.id) { PluginPanel(library,open) { plugins=false } } else {
                                Text("Settings", fontSize = 26.sp, fontWeight = FontWeight.Bold)
                                Block {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("Advanced mode", Modifier.weight(1f))
                                        Switch(advanced, { advanced = it })
                                    }
                                    Text("Show native timing and audio output details across the studio.", color = Mist)
                                }
                                Text(stringResource(R.string.tagline), color = Mint)
                                Tool("Plugin manager") { plugins=true }
                            }
                        }
                    }
                    if (advanced && page < 3) Diagnostics(rate, beats, bpm, frame)
                }
                if (!rail) NavigationBar(containerColor = Panel, windowInsets = WindowInsets(0)) {
                    names.forEachIndexed { i, name ->
                        NavigationBarItem(page == i, { page = i }, icon = { if (i == 5) RackIcon() else Icon(icons[i], null) },
                            label = { Text(name, fontSize = 11.sp, maxLines = 1) }, colors = NavigationBarItemDefaults.colors(
                                indicatorColor = Mint, selectedIconColor = Ink))
                    }
                }
            }
        }
    }
}

@Composable
internal fun Block(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().background(Panel, Corners).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
}

@Composable
internal fun Label(title: String) {
    Text(title, fontSize = 12.sp, letterSpacing = 1.3.sp, color = Mist, fontWeight = FontWeight.Bold)
}

@Composable
private fun Pulse(beat: Double, beats: Int, open: Boolean, held: Boolean, bpm: Int) {
    Column(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(
        Color(0xFF263F40), Color(0xFF1B2632))), Corners).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Label(if (held) "PAUSED" else if (open) "PLAYING" else "READY")
            Text("$beats/4", color = Mint, fontWeight = FontWeight.Bold)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(beats) { index ->
                val active = beat.toLong() % beats == index.toLong()
                Box(Modifier.weight(1f).height(62.dp).background(
                    if (active) Mint else Color(0xFF374751), RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center) {
                    Text("${index + 1}", fontWeight = FontWeight.Bold, fontSize = 22.sp,
                        color = if (active) Ink else Color.White)
                }
            }
        }
        LinearProgressIndicator(progress = { (beat % beats / beats).toFloat() },
            modifier = Modifier.fillMaxWidth(), trackColor = Color(0xFF40545B))
        Text("%.3f s per bar".format(Tempo(bpm).barSeconds(beats)), color = Mist)
    }
}

@Composable
private fun TempoPanel(bpm: Int, beats: Int, editable: Boolean, setBpm: (Int) -> Unit, setMeter: (Int) -> Unit) {
    var lastTap by remember(editable) { mutableLongStateOf(0L) }
    Block {
        Label("TEMPO")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("$bpm", fontSize = 40.sp, fontWeight = FontWeight.Bold)
            Text(" BPM", Modifier.weight(1f), color = Mist)
            IconButton({ setBpm(bpm - 1) }, enabled = editable && bpm > 20) { Text("−", fontSize = 26.sp) }
            IconButton({ setBpm(bpm + 1) }, enabled = editable && bpm < 400) { Icon(Icons.Default.Add, "Increase tempo") }
        }
        Slider(bpm.toFloat(), { setBpm(it.roundToInt()) }, enabled = editable, valueRange = 20f..400f,
            modifier = Modifier.semantics { contentDescription = "Tempo" })
        if (!editable) Text("Stop to change tempo or meter.", color = Mist)
        else {
            OutlinedButton({
                val now = SystemClock.elapsedRealtime()
                val interval = now - lastTap
                if (lastTap > 0 && interval in 150L..3000L) setBpm((60000.0 / interval).roundToInt())
                lastTap = now
            }, Modifier.fillMaxWidth()) { Text(if (lastTap == 0L) "Tap tempo" else "Tap again") }
            Label("TIME SIGNATURE")
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                for (meter in 2..7) {
                    TextButton({ setMeter(meter) }, colors = ButtonDefaults.textButtonColors(
                        containerColor = if (beats == meter) Mint else Color.Transparent,
                        contentColor = if (beats == meter) Ink else Mist)) { Text("$meter/4") }
                }
            }
        }
    }
}

@Composable
private fun Diagnostics(rate: Int, beats: Int, bpm: Int, frame: Long) {
    Block {
        Label("AUDIO OUTPUT")
        val hz = if (rate > 0) rate else 48000
        val frames = NativeEngine.frameAtTick(beats * 960L, bpm, hz)
        Text("$frames frames per bar at $hz Hz")
        if (rate <= 0) Text("48 kHz reference. Press Play for live output details.", color = Mist)
        else {
            Text("Device ID ${NativeEngine.info(1)}   ·   Buffer ${NativeEngine.info(0)} frames")
            val xruns = NativeEngine.info(2)
            Text("Underruns  ${if (xruns < 0) "Unavailable" else xruns.toString()}")
            val peak = NativeEngine.info(3)
            Text(if (peak <= 0) "Sample peak  —" else
                "Sample peak  %.1f dBFS".format(20 * kotlin.math.log10(peak / 10000.0)))
            Text("Rendered  $frame frames")
        }
    }
}
