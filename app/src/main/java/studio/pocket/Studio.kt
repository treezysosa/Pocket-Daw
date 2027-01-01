package studio.pocket

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.foundation.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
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

private val Corners = RoundedCornerShape(18.dp)

@Composable
internal fun Studio(rate: Int, held: Boolean, toggle: (Int) -> Unit, stop: () -> Unit, library: Library, streamOpen: () -> Boolean) {
    var page by rememberSaveable { mutableStateOf(Workspace.Home) }
    var entry by rememberSaveable { mutableStateOf("") }
    var lane by rememberSaveable { mutableIntStateOf(0) }
    var revision by rememberSaveable { mutableIntStateOf(0) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var timing by rememberSaveable { mutableStateOf(false) }
    val advanced=library.advancedMode
    val project = library.current
    var selection by rememberSaveable { mutableStateOf<StudioMode?>(null) }
    library.performance?.let { PerformPanel(library,it,rate,{toggle(project.bpm)},stop); return }
    library.waveEditor?.let { session ->
        SampleEditor(library,session)
        return
    }
    var recorder by rememberSaveable(project.id) { mutableStateOf(false) }
    val mode=selection
    if(mode==null) {
        ModePicker(project) {
            selection=it
            page=when(it) { StudioMode.Beat -> Workspace.Create; StudioMode.Song -> Workspace.Home; StudioMode.Both -> Workspace.Arrange }
            recorder=it==StudioMode.Song
        }
        return
    }
    val tabs=when(mode) {
        StudioMode.Beat -> mainTabs-Workspace.Record
        StudioMode.Song -> listOf(Workspace.Home,Workspace.Record,Workspace.Arrange,Workspace.Mix)
        StudioMode.Both -> mainTabs
    }
    if (recorder) {
        BackHandler(enabled=library.recording==null) { recorder=false }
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
    val diagnostics=advanced && (page==Workspace.Home || page==Workspace.Mix || page==Workspace.Settings)
    val needFrame by rememberUpdatedState(diagnostics || page==Workspace.Projects)
    LaunchedEffect(rate) {
        while (rate > 0 && streamOpen()) {
            if(NativeEngine.info(11)==1) {
                stop()
                library.message="WAV read failed. Check project media and local storage."
                break
            }
            if (NativeEngine.info(0) < 0) {
                disconnected = true
                stop()
                break
            }
            if(needFrame) frame = NativeEngine.position()
            musicalTick=NativeEngine.songTick()
            delay(40)
        }
    }
    // Read the full clock only in editors with a continuous playhead.
    val beat by remember(rate) { derivedStateOf { musicalTick.toDouble()/PPQ } }
    val wholeBeat by remember(rate) { derivedStateOf { musicalTick/PPQ } }
    val rackStep by remember(rate) { derivedStateOf { musicalTick/STEP } }
    val seconds by remember(rate) { derivedStateOf { if(rate>0) frame/rate else 0L } }
    val tempoLane=remember(project.arrangement.automation) {
        project.arrangement.automation.find { it.target==TEMPO_LANE }
    }
    val displayedTempo by remember(rate,tempoLane,bpm) {
        derivedStateOf { tempoLane?.at(musicalTick.coerceAtMost(MAX_TICK.toLong()).toInt(),bpm) ?: bpm }
    }
    val rack = project.arrangement.rack
    LaunchedEffect(open,project.arrangement) { if (open) project.arrangement.publishMixer() }
    LaunchedEffect(open, project.arrangement.effects) {
        if (open) project.arrangement.effects.publish()
    }
    LaunchedEffect(rate, rack) {
        if (open) library.refreshRack(rack)
    }
    fun navigate(destination:Workspace,start:String="",row:Int=0) {
        adding=false
        if(destination==Workspace.Record) {
            if(open) stop()
            recorder=true
            return
        }
        entry=start
        lane=row
        page=destination
        revision++
    }
    fun projects(action:String) = navigate(Workspace.Projects,action)
    fun perform(drums:Boolean=false) {
        adding=false
        if(open) stop()
        library.performance=Performance(library).apply {
            if(drums) { pads=true; sound="Volt banks" }
        }
    }
    BackHandler(page!=Workspace.Home) { navigate(Workspace.Home) }
    val wave=rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if(uri!=null) library.addWave(uri) { navigate(Workspace.Arrange,row=library.current.arrangement.tracks.lastIndex) }
    }
    val midi=rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if(uri!=null) library.importMidi(uri) { notes ->
            val next=library.current.arrangement.appendMidi(notes)
            library.arrange(next)
            navigate(Workspace.Arrange,"Roll",next.tracks.lastIndex)
        }
    }
    if(adding) Editor("Add to project",{adding=false}) {
        val a=project.arrangement
        val room=a.tracks.size<64 && a.tracks.sumOf { it.clips.size }<2048
        if(open) Text("Stop playback to add a new track.")
        if(!room) Text("Track or clip limit reached.")
        Label("CREATE")
        Tools {
            Tool("Instrument",room && !open) {
                library.arrange(a.appendLane("Instrument ${a.tracks.size+1}"))
                navigate(Workspace.Arrange,"Instrument",a.tracks.size)
            }
            Tool("Drums") { navigate(Workspace.Create) }
        }
        Tools {
            Tool("Piano roll",room && !open) {
                library.arrange(a.appendLane("Melody ${a.tracks.size+1}",Clip(0,beats*4,steps=0,notes=emptyList())))
                navigate(Workspace.Arrange,"Roll",a.tracks.size)
            }
            Tool("Record vocals",!open) { navigate(Workspace.Record) }
        }
        Label("IMPORT AT SONG START")
        Tools {
            Tool("Audio WAV",room && !open) { adding=false; wave.launch(arrayOf("*/*")) }
            Tool("MIDI file",room && !open) { adding=false; midi.launch(arrayOf("*/*")) }
        }
        Label("MIX")
        Tools {
            Tool("Effects") { navigate(Workspace.Mix,"Effects") }
            Tool("Automation") { navigate(Workspace.Mix,"Automation") }
        }
    }
    if(timing) Editor("Tempo & meter",{timing=false},"Done") {
        TempoPanel(bpm,beats,!open,{library.edit(project.copy(bpm=it))},{library.edit(project.copy(beats=it))})
        Pulse(beat,beats,open,held,bpm)
    }
    val selected=if(page==Workspace.Projects) Workspace.Home else page
    BoxWithConstraints(Modifier.safeDrawingPadding().imePadding().fillMaxSize()) {
        val rail = maxWidth >= 600.dp || maxHeight < 450.dp
        val dual = maxWidth >= 760.dp
        val compact = maxWidth - (if(rail) 86.dp else 0.dp) < 380.dp
        Row {
            if (rail) {
                Column(Modifier.fillMaxHeight().width(86.dp).background(Panel)
                    .verticalScroll(rememberScrollState()).padding(vertical = 12.dp)) {
                    tabs.forEach { tab ->
                        NavigationRailItem(selected == tab, { navigate(tab) },
                            icon = { TabIcon(tab) }, label = { Text(tab.name, fontSize = 11.sp, maxLines = 1) },
                            colors = NavigationRailItemDefaults.colors(indicatorColor = Mint, selectedIconColor = Ink))
                    }
                }
            }
            Column(Modifier.weight(1f).fillMaxHeight()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).heightIn(min = 56.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    if(!compact) Row(horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        listOf(10, 22, 30, 17, 9).forEach {
                            Box(Modifier.size(4.dp, it.dp).background(Mint, Corners))
                        }
                    }
                    if(!compact) Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f).clickable { projects("") }.semantics { contentDescription="Project library" }) {
                        Text(stringResource(R.string.app_name), fontSize = 12.sp, color = Mist, maxLines=1)
                        Text(project.name, fontWeight = FontWeight.Bold, fontSize = 17.sp,
                            maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    }
                    IconButton({ library.history(true); if(page==Workspace.Arrange) navigate(Workspace.Arrange) },enabled=!open && library.canUndo) {
                        Text("↶",Modifier.semantics { contentDescription="Undo arrangement" },fontSize=26.sp)
                    }
                    IconButton({adding=true}) { Icon(Icons.Default.Add,"Quick add",tint=Mint) }
                    IconButton({navigate(Workspace.Settings)}) { Icon(Icons.Default.Settings,"Settings") }
                    if(!compact) TextButton({ library.chooseAdvanced(!advanced) }) {
                        Text(if (advanced) "Advanced" else "Simple")
                    }
                }
                if (rate < 0 || disconnected) {
                    Text("Audio unavailable. Check the output and press Play to retry.",
                        Modifier.padding(12.dp), color = Color(0xFFFFA69D))
                }
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(key(revision, project.id) { rememberScrollState() })
                    .padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    CompositionLocalProvider(LocalAdvanced provides advanced) {
                        key(revision) {
                            when (page) {
                                Workspace.Home -> StartScreen(library,dual,mode,
                                    { if(open) stop(); selection=null },
                                    { if(open) stop(); wave.launch(arrayOf("*/*")) },
                                    { if(open) stop(); midi.launch(arrayOf("*/*")) },stop,{adding=true},{navigate(it)},::projects) { tool ->
                                    when(tool) {
                                        HomeTool.NEW -> projects("New project")
                                        HomeTool.TEMPLATES -> projects("Templates")
                                        HomeTool.WRITE -> projects("Write")
                                        HomeTool.EXPORT -> { stop(); projects("Export") }
                                        HomeTool.SAMPLES -> { stop(); projects("Wave") }
                                        HomeTool.KEYS,HomeTool.PADS -> perform(tool==HomeTool.PADS)
                                        HomeTool.INSTRUMENTS -> { if(open) stop(); navigate(Workspace.Arrange,"Instrument") }
                                        HomeTool.CHANNELS -> navigate(Workspace.Mix,"Channels")
                                        HomeTool.FX -> navigate(Workspace.Mix,"Effects")
                                        HomeTool.AUTOMATION -> navigate(Workspace.Mix,"Automation")
                                        HomeTool.MASTER -> navigate(Workspace.Mix,"Mastering")
                                    }
                                }
                                Workspace.Create -> key(project.id) {
                                    Tools {
                                        Button({perform()},enabled=!open) { Text("Perform") }
                                        Tool("Instruments",!open) { navigate(Workspace.Arrange,"Instrument") }
                                        Tool("Record take") { navigate(Workspace.Record) }
                                        Tool("Play pads",!open) { perform(true) }
                                        Tool("Samples",!open) { projects("Wave") }
                                    }
                                    ChannelRack(library,rackStep/4.0,open) { navigate(Workspace.Arrange) }
                                }
                                Workspace.Projects -> Projects(library,stop,seconds,entry)
                                Workspace.Arrange -> key(project.id) { Playlist(library,beat,open,entry,lane) }
                                Workspace.Record -> Unit
                                Workspace.Mix -> {
                                    var showFx by rememberSaveable { mutableStateOf(entry=="Effects") }
                                    var console by rememberSaveable { mutableStateOf(entry=="Channels") }
                                    var automation by rememberSaveable { mutableStateOf(entry=="Automation") }
                                    var mastering by rememberSaveable { mutableStateOf(entry=="Mastering") }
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
                                    val clickControls: @Composable () -> Unit = {
                                        Block {
                                            Row(verticalAlignment=Alignment.CenterVertically) {
                                                Text("Metronome",Modifier.weight(1f),fontSize=19.sp,fontWeight=FontWeight.Bold)
                                                Button({ library.edit(project.copy(mute = !mute)) }) { Text(if (mute) "Unmute" else "Mute") }
                                            }
                                            Fader("Level",volume,0..100,80) { library.edit(project.copy(volume=it)) }
                                        }
                                    }
                                    if (dual) Row(horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                                        Box(Modifier.weight(1f)) { clickControls() }
                                        Box(Modifier.weight(1.2f)) { RackMixer(library) }
                                    } else {
                                        clickControls()
                                        RackMixer(library)
                                    }
                                    }
                                }
                                Workspace.Settings -> {
                                    var plugins by rememberSaveable { mutableStateOf(false) }
                                    if(plugins) key(project.id) { PluginPanel(library,open) { plugins=false } } else {
                                        Tools { Text("Settings", fontSize = 26.sp, fontWeight = FontWeight.Bold); Appearance() }
                                        Block {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text("Advanced mode", Modifier.weight(1f))
                                                Switch(advanced, library::chooseAdvanced)
                                            }
                                            Text("Show native timing and audio output details across the studio.", color = Mist)
                                        }
                                        Text(stringResource(R.string.tagline), color = Mint)
                                        Tool("Plugin manager") { plugins=true }
                                        PlaybackSettings(library,rate)
                                    }
                                }
                            }
                        }
                    }
                    if (diagnostics) Diagnostics(rate, beats, bpm, frame)
                }
                Row(Modifier.fillMaxWidth().background(Panel).padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(when { library.playRange.end>0 -> "LOOP"; library.playRange.active -> "FROM CURSOR"; else -> "BAR  /  BEAT" }, color = Mist, fontSize = 11.sp, letterSpacing = 1.sp)
                        Text("%03d · %02d".format(wholeBeat / beats + 1, wholeBeat % beats + 1),
                            fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    }
                    TextButton({timing=true},Modifier.semantics { contentDescription="Edit tempo" },
                        contentPadding=PaddingValues(horizontal=4.dp)) {
                        Column(horizontalAlignment=Alignment.CenterHorizontally) {
                            Text("$displayedTempo",fontWeight=FontWeight.Bold,fontSize=18.sp)
                            Text("BPM",fontSize=10.sp)
                        }
                    }
                    FilledIconButton({ library.edit(project.copy(mute = !mute)) }, Modifier.size(48.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = if (mute) Ink else Lilac, contentColor = if (mute) Mist else Ink)) {
                        Icon(if (mute) Icons.Default.Close else Icons.Default.Notifications,
                            if (mute) "Unmute metronome" else "Mute metronome")
                    }
                    if(!compact && mode!=StudioMode.Beat) FilledIconButton({ recorder=true },Modifier.size(48.dp),enabled=!open,
                        colors=IconButtonDefaults.filledIconButtonColors(containerColor=Ink)) {
                        Box(Modifier.size(20.dp).background(Color(0xFFFF647C),androidx.compose.foundation.shape.CircleShape)
                            .semantics { contentDescription="Open recorder" })
                    }
                    FilledIconButton(stop, Modifier.size(48.dp), enabled = open,
                        colors = IconButtonDefaults.filledIconButtonColors(containerColor = androidx.compose.ui.graphics.lerp(Panel,Mist,.15f))) {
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
                if (!rail) NavigationBar(containerColor = Panel, windowInsets = WindowInsets(0)) {
                    tabs.forEach { tab ->
                        NavigationBarItem(selected == tab, { navigate(tab) }, icon = { TabIcon(tab) },
                            label = { Text(tab.name, fontSize = 11.sp, maxLines = 1) }, colors = NavigationBarItemDefaults.colors(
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
        androidx.compose.ui.graphics.lerp(Panel,Mint,.14f), Panel)), Corners).padding(16.dp),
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

@Composable
private fun PlaybackSettings(library:Library,rate:Int) {
    var show by rememberSaveable { mutableStateOf(false) }
    Tool("Playback settings") { show=true }
    if(!show) return
    Editor("Playback settings",{show=false},"Done") {
        Label("OUTPUT BUFFER")
        PlaybackMode.entries.forEach { mode ->
            Row(Modifier.fillMaxWidth().selectable(selected=library.playbackMode==mode,enabled=rate<=0,role=Role.RadioButton) { library.choosePlayback(mode) },
                verticalAlignment=Alignment.CenterVertically) {
                RadioButton(library.playbackMode==mode,null,Modifier.padding(12.dp),enabled=rate<=0)
                Text(mode.title)
            }
        }
        Text(when(library.playbackMode) {
            PlaybackMode.SYSTEM -> "Use the buffer chosen by the device."
            PlaybackMode.LIVE -> "Request two hardware bursts for quicker response. Grow the buffer after underruns."
            PlaybackMode.ADAPTIVE -> "Try a smaller buffer after 10 seconds of light load. Grow after underruns or repeated overload and keep the extra headroom until Stop."
            PlaybackMode.STABLE -> "Request at least four bursts where possible and grow after underruns."
        })
        if(rate>0) {
            Text("Stop playback to change modes.",color=Mist)
            if(library.bufferStatus.isNotEmpty()) Text(library.bufferStatus)
            var stats by remember(rate) { mutableStateOf("") }
            LaunchedEffect(rate) {
                while(true) {
                    val size=NativeEngine.info(0)
                    val burst=NativeEngine.info(4)
                    val xruns=NativeEngine.info(2)
                    if(size>0) stats=buildString {
                        appendLine("$rate Hz · $size frames · %.1f ms buffer".format(size*1000.0/rate))
                        appendLine("Burst size  $burst frames")
                        appendLine("Streaming clips  ${NativeEngine.info(8)} · Late pages  ${NativeEngine.info(9)}")
                        appendLine("Sample buffers  %.2f MiB".format(NativeEngine.info(10)/1048576.0))
                        appendLine("Callback load  %.1f%%".format(NativeEngine.info(6)/10.0))
                        appendLine("Over-budget callbacks  ${NativeEngine.info(7)}")
                        append("Underruns  "+if(xruns<0) "Unavailable" else xruns)
                    }
                    delay(500)
                }
            }
            Text(stats,color=Mint)
        } else Text("Press Play and reopen this panel for live measurements. Recording uses separate settings.",color=Mist)
    }
}

internal val LocalAdvanced = compositionLocalOf { false }
