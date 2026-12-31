package studio.pocket

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.*
import studio.pocket.Param.*
import studio.pocket.Instrument.*
import kotlin.math.roundToInt

@Composable
internal fun rememberPreview(library: Library, open: Boolean): (Patch?, Note) -> Unit {
    val player = remember { Audition() }
    val scope = rememberCoroutineScope()
    var job by remember { mutableStateOf<Job?>(null) }
    DisposableEffect(open) { onDispose { job?.cancel(); player.close() } }
    return { patch, note ->
        if (!open && !note.muted) {
            job?.cancel()
            job = scope.launch {
                try {
                    if (patch == null) player.play(note)
                    else player.play(library.renderPreview(library.current, patch, note), true)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    library.message = e.message ?: "Preview unavailable"
                }
            }
        }
    }
}

@Composable
internal fun Control(label: String, value: Int, range: IntRange, change: (Int) -> Unit) {
    var draft by remember(label,value) { mutableIntStateOf(value) }
    Column {
        Text("$label   $draft", color = Mint)
        if (range.first < range.last) Slider(draft.toFloat(), { draft = it.roundToInt() },
            valueRange = range.first.toFloat()..range.last.toFloat(), onValueChangeFinished = { change(draft) })
    }
}

@Composable
internal fun InstrumentEditor(library: Library, row: Int, open: Boolean, cursor: Int,
                              add: (Clip) -> Unit, exit: () -> Unit) {
    BackHandler(onBack = exit)
    val project = library.current
    val a = project.arrangement
    val track = a.tracks[row]
    val patch = track.patch
    val hear = rememberPreview(library, open)
    fun applyPatch(value: Patch?) = library.arrange(a.replace(row, track.copy(patch = value)))
    var browsing by remember { mutableStateOf(false) }
    if (browsing && !open) {
        SoundBrowser(library,row) { browsing = false }
        return
    }
    Tools {
        Tool("‹ Playlist", click = exit)
        Tool("Sounds", !open) { browsing = true }
        Text(track.name, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        if (patch != null) Tool("Detach", !open) { applyPatch(null) }
    }
    if (open) {
        Text("Stop playback to change instruments.")
        return
    }
    Instrument.entries.chunked(4).forEach { group ->
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            group.forEach { kind ->
                val tint = colors[kind.ordinal % colors.size]
                Box(Modifier.weight(1f).background(if (kind == patch?.kind) tint else Panel, RoundedCornerShape(12.dp))
                    .clickable { if (patch?.kind != kind) applyPatch(factory(kind).values.first()) }
                    .padding(horizontal = 5.dp, vertical = 17.dp)) {
                    Text(kind.title, color = if (kind == patch?.kind) androidx.compose.ui.graphics.Color.Black else tint,
                        fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }
        }
    }
    if (patch == null) {
        Text("Choose a sound for this track’s notes and patterns. Audio clips keep their original sound.")
        return
    }
    val kind = patch.kind
    Text(kind.description, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    var saving by remember { mutableStateOf(false) }
    val advanced = LocalAdvanced.current
    var detailed by rememberSaveable(row,kind,advanced) { mutableStateOf(advanced) }
    val presets = remember(kind,a.presets) {
        factory(kind).toList() + a.presets.filterValues { it.kind == kind }.toList()
    }
    val current = presets.indexOfFirst { it.second == patch }
    var choosing by rememberSaveable(row,kind) { mutableStateOf(false) }
    Tools {
        Tool("Presets · ${presets.getOrNull(current)?.first ?: "Custom"}") { choosing = true }
        val sounds = remember(presets) { presets.map { it.second }.distinct() }
        Tool("Next preset", sounds.size > 1 || current < 0) {
            applyPatch(sounds[(sounds.indexOf(patch)+1)%sounds.size])
        }
        Tool(if (detailed) "Fewer controls" else "More controls") { detailed = !detailed }
        Tool("Save preset", a.presets.size < 64) { saving = true }
    }
    if (choosing) {
        var query by rememberSaveable { mutableStateOf("") }
        AlertDialog(onDismissRequest = { choosing=false },title = { Text("Choose preset") },
            text = {
                Column {
                    OutlinedTextField(query,{ query=it },singleLine=true,label={ Text("Search presets") })
                    val matches = presets.filter { it.first.contains(query.trim(),ignoreCase=true) }
                    if (matches.isEmpty()) Text("No matching presets")
                    LazyColumn(Modifier.heightIn(max=320.dp)) {
                        items(matches) { (name,value) ->
                            TextButton({ applyPatch(value); choosing=false },Modifier.fillMaxWidth()) {
                                Text(if (value==patch) "✓ $name" else name)
                            }
                        }
                    }
                }
            },confirmButton = { TextButton({ choosing=false }) { Text("Close") } })
    }
    if (saving) Editor("Project preset", { saving = false }) {
        var name by remember { mutableStateOf("") }
        OutlinedTextField(name, { name = it.take(40) }, label = { Text("Name") })
        Tool("Save", name.isNotBlank() && name.trim() !in a.presets) {
            library.arrange(a.copy(presets = a.presets + (name.trim() to patch)))
            saving = false
        }
    }
    key(kind) {
        var zoneIndex by remember { mutableIntStateOf(0) }
        var velocity by remember { mutableIntStateOf(104) }
        var base by remember { mutableIntStateOf(if (kind == CITRON) 36 else 60) }
        var taps by remember { mutableStateOf(listOf<Note>()) }
        var writing by remember { mutableStateOf(false) }
        val pads = kind == VOLT || kind == MOSAIC
        val keys = if (pads) patch.zones.map { it.low }.distinct().sorted() else (base..base+11).toList()
        Tools {
            Tool(if (writing) "Stop entry" else "Step entry") { writing = !writing }
            if (!pads) {
                Tool("− Oct", base >= 12) { base -= 12 }
                Tool("+ Oct", base <= 104) { base += 12 }
            }
            if (taps.isNotEmpty()) {
                Tool("Insert ${taps.size} steps", cursor <= END-taps.size && a.tracks.sumOf { it.clips.size } < 2048) {
                    add(Clip(cursor,taps.size,notes = taps))
                    taps = emptyList()
                    writing = false
                }
                Tool("Clear") { taps = emptyList() }
            }
        }
        if (writing) Text("Each tap adds a sixteenth. Insert before leaving to keep your notes.")
        keys.chunked(if (pads) 4 else 6).forEach { group ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                group.forEach { midi ->
                    FilledTonalButton({
                        val n = Note(0,STEP,midi,velocity,(patch[CHANNEL]-1).coerceAtLeast(0))
                        hear(patch,n)
                        if (pads) zoneIndex = patch.zones.indexOfFirst { it.low == midi }
                        if (writing && taps.size < NOTE_LIMIT) taps = taps + n.copy(tick = taps.size*STEP)
                    }, Modifier.weight(1f), contentPadding = PaddingValues(2.dp)) { Text(pitchLabel(midi)) }
                }
            }
        }
        Control("Velocity",velocity,1..127) { velocity = it }
        val saved = a.presets.filterValues { it.kind == kind }
        if (detailed && saved.isNotEmpty()) Tools {
            saved.keys.forEach { name ->
                Tool("Remove $name") { library.arrange(a.copy(presets = a.presets - name)) }
            }
        }
        if (detailed && patch.zones.isNotEmpty()) {
            val index = zoneIndex.coerceIn(patch.zones.indices)
            ZoneEditor(library,project,patch,index,{zoneIndex = it},::applyPatch)
        }
        val params = when (kind) {
            LUMEN -> listOf(BLEND,DRIVE)
            FLUX -> listOf(WAVE1,WAVE2,BLEND,VOICES,DETUNE,SPREAD)
            CITRON -> listOf(WAVE1,ENV,ACCENT,DRIVE)
            PRISM -> listOf(SYNC) + Param.entries.slice(WAVE1.ordinal..PHASE3.ordinal)
            HALO -> listOf(VOICES,DETUNE,SPREAD,BLEND,ARP)
            MERIDIAN -> listOf(PROGRAM,BANK)
            else -> listOf(ROTATE)
        } + listOf(ATTACK,DECAY,SUSTAIN,RELEASE,FILTER,CUTOFF,RESONANCE) +
            (if (!pads && kind != ATLAS) listOf(GLIDE,RATE,DEPTH) else emptyList()) +
            (if (kind != CITRON) listOf(POLY) else emptyList()) + CHANNEL
        val visible = if (detailed) params else listOf(ATTACK,RELEASE,CUTOFF)
        visible.forEach { param ->
            val names = when (param) {
                WAVE1,WAVE2,WAVE3 -> listOf("Sine","Triangle","Saw","Square","Noise")
                FILTER -> listOf("Low pass","High pass","Band pass")
                ARP -> listOf("Off","1/8","1/16","1/32")
                SYNC,ROTATE -> listOf("Off","On")
                else -> null
            }
            if (names == null) Control(if (!detailed) when(param) { ATTACK -> "Fade in (ms)"; RELEASE -> "Release (ms)"; else -> "Filter cutoff" } else if(kind==LUMEN && param==BLEND) "Modulation depth" else if(kind==LUMEN && param==DRIVE) "Modulation decay rate" else param.label,patch[param],param.range) { applyPatch(patch.set(param,it)) }
            else Tools {
                Text(param.label)
                names.forEachIndexed { i,name ->
                    if (kind != CITRON || param != WAVE1 || i in 2..3)
                        Tool(if (patch[param] == i) "✓ $name" else name) { applyPatch(patch.set(param,i)) }
                }
            }
        }
    }
}

@Composable
private fun ZoneEditor(library: Library, project: Project, patch: Patch, index: Int, select: (Int) -> Unit, save: (Patch) -> Unit) {
    val z = patch.zones[index]
    fun update(next: Zone) = save(patch.copy(zones = patch.zones.toMutableList().apply { set(index,next) }))
    Tools {
        Tool("Previous",index > 0) { select(index-1) }
        Text("Zone ${index+1} / ${patch.zones.size}")
        Tool("Next",index < patch.zones.lastIndex) { select(index+1) }
        Tool("Layer",patch.zones.size < 128) {
            save(patch.copy(zones = patch.zones + z))
            select(patch.zones.size)
        }
        Tool("Remove",patch.zones.size > 1) {
            save(patch.copy(zones = patch.zones.filterIndexed { i,_ -> i != index }))
            select(0)
        }
    }
    Text(project.assets.find { it.hash == z.sample }?.name ?: "Built-in sound · Attach WAV files in Projects")
    Tools {
        Tool("Built-in") { update(z.copy(sample = "")) }
        project.assets.forEach { asset -> Tool(asset.name) { update(z.copy(sample = asset.hash)) } }
    }
    val asset = project.assets.find { it.hash == z.sample }
    if (asset != null) key(asset.hash) {
        val map by produceState<SampleMap?>(null) {
            try { value = library.analyze(asset) }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { library.message = "Select an available 16-bit PCM WAV." }
        }
        map?.let { m ->
            Canvas(Modifier.fillMaxWidth().height(90.dp).background(Panel)) {
                m.peaks.forEachIndexed { i,peak ->
                    val x = i*size.width/m.peaks.size
                    val y = size.height*.5f
                    val color = if (i*10000/m.peaks.size in z.start until z.end) Mint else colors[7]
                    drawLine(color,androidx.compose.ui.geometry.Offset(x,y-y*peak),
                        androidx.compose.ui.geometry.Offset(x,y+y*peak),size.width/m.peaks.size)
                }
            }
            Tools {
                m.bpm?.let { Text("≈ $it BPM") }
                m.root?.let { Tool("Use estimated ${pitchLabel(it)}") { update(z.copy(root = it)) } }
                if (patch.kind == MOSAIC) {
                    fun slice(cuts: List<Int>) {
                        save(patch.copy(zones = slices(asset.hash,cuts)))
                        select(0)
                    }
                    Tool("Transients",m.cuts.size > 2) { slice(m.cuts) }
                    val beats = m.seconds*project.bpm/60
                    Tool("Beat cuts",beats > 1 && beats <= 64) {
                        slice(listOf(0)+(1..64).map { (10000*it/beats).roundToInt() }.filter { it in 1..9999 }+10000)
                    }
                }
            }
        }
    }
    if (patch.kind == MOSAIC) Tools {
        listOf(4,8,16,32).forEach { count ->
            Tool("Slice all ×$count") {
                save(patch.copy(zones = slices(z.sample,divisions(count))))
                select(0)
            }
        }
    }
    Tools {
        if (z.sample.isNotEmpty() || patch.kind != VOLT) {
            Tool(if (z.reverse) "Reverse ✓" else "Reverse") { update(z.copy(reverse = !z.reverse)) }
            Tool(if (z.loop) "Loop ✓" else "Loop") { update(z.copy(loop = !z.loop)) }
            if (z.sample.isNotEmpty()) Tool(if (z.normalize) "Normalize ✓" else "Normalize") {
                update(z.copy(normalize = !z.normalize))
            }
        }
    }
    if (patch.kind != VOLT || z.sample.isNotEmpty()) {
        Control("Start · 1/100 %",z.start,0 until z.end) { update(z.copy(start = it)) }
        Control("End · 1/100 %",z.end,z.start+1..10000) { update(z.copy(end = it)) }
        Control("Root",z.root,0..127) { update(z.copy(root = it)) }
    }
    if (patch.kind == ATLAS) {
        Control("Lowest key",z.low,0..z.high) { update(z.copy(low = it)) }
        Control("Highest key",z.high,z.low..127) { update(z.copy(high = it)) }
    } else Control("Pad key",z.low,0..127) { update(z.copy(low = it,high = it,root = it)) }
    Control("Pitch",z.tune,-36..36) { update(z.copy(tune = it)) }
    Control("Gain",z.level,0..150) { update(z.copy(level = it)) }
    Control("Pan",z.pan,-100..100) { update(z.copy(pan = it)) }
    Control("Choke group",z.choke,0..16) { update(z.copy(choke = it)) }
    Control("Minimum velocity",z.minVelocity,1..z.maxVelocity) { update(z.copy(minVelocity = it)) }
    Control("Maximum velocity",z.maxVelocity,z.minVelocity..127) { update(z.copy(maxVelocity = it)) }
}
