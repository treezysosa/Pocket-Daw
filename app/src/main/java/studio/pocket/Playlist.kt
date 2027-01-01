package studio.pocket

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.*

private val brightTracks = listOf(0xff64e6bf, 0xffad96ff, 0xffffb478, 0xff68cfff,
    0xfffa88af, 0xffcee078, 0xffff8c79, 0xffa1b8dc).map { Color(it) }
private val deepTracks=brightTracks.map { androidx.compose.ui.graphics.lerp(Color.Black,it,.43f) }
internal val colors get()=if(Panel.luminance()>.5f) deepTracks else brightTracks

@Composable
internal fun Tools(content: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically, content = content)
}

@Composable
internal fun Tool(name: String, enabled: Boolean = true, click: () -> Unit) {
    FilledTonalButton(click, modifier = Modifier.heightIn(min=48.dp), enabled = enabled, contentPadding = PaddingValues(horizontal = 12.dp),
        shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = Panel, contentColor = Mint)) { Text(name) }
}

// Sixteenth steps. A zero end plays forward without wrapping.
data class PlayRange(val start:Int=0,val end:Int=0) {
    init { require(start in 0 until END && (end==0 || end in (start+1)..END)) }
    val active get()=start!=0 || end!=0
}

@Composable
internal fun Playlist(library: Library, beat: Double, open: Boolean, entry:String="", lane:Int=0) {
    val p = library.current
    val a = p.arrangement
    val bar = p.beats * 4
    var row by rememberSaveable { mutableIntStateOf(lane) }
    var selected by rememberSaveable { mutableIntStateOf(if(entry=="Roll") 0 else -1) }
    var cursor by rememberSaveable { mutableIntStateOf(0) }
    var snap by rememberSaveable { mutableIntStateOf(4) }
    var zoom by rememberSaveable { mutableFloatStateOf(11f) }
    var scroll by rememberSaveable { mutableFloatStateOf(0f) }
    var dialog by rememberSaveable { mutableStateOf("") }
    var copied by remember { mutableStateOf<Clip?>(null) }
    var multi by remember { mutableStateOf(false) }
    var picks by remember(a.tracks) { mutableStateOf(emptySet<ClipRef>()) }
    val waves=remember(p.id,p.assets,library.missing) { mutableStateMapOf<String,SampleMap>() }
    val sources=remember(a.tracks) { a.tracks.flatMap { it.clips }.map { it.source }.filter { it.isNotEmpty() }.toSet() }
    LaunchedEffect(sources,waves,p.assets,library.missing) {
        for(asset in p.assets) {
            if(asset.hash !in sources || asset.hash in waves || asset in library.missing) continue
            try { waves[asset.hash]=library.analyze(asset) }
            catch(e:kotlinx.coroutines.CancellationException) { throw e }
            catch(_:java.io.IOException) { /* Keep the filename visible for unavailable media. */ }
            catch(_:IllegalArgumentException) { /* Unsupported media has no preview. */ }
        }
    }
    fun editGroup(edit:GroupEdit,delta:Int=0) {
        val next=a.editClips(picks,edit,delta)
        if(next==null) library.message="Selection exceeds the timeline or clip limit."
        else { library.arrange(next); multi=false; selected=-1; picks=emptySet() }
    }
    val r = row.coerceIn(a.tracks.indices)
    val t = a.tracks[r]
    val c = t.clips.getOrNull(selected)
    val canAdd = a.tracks.sumOf { it.clips.size } < 2048
    fun track(value: Track) = library.arrange(a.replace(r, value))
    fun add(value: Clip) {
        if (!canAdd) return
        track(t.copy(clips = t.clips + value))
        selected = t.clips.size
        cursor = value.start
    }
    fun update(value: Clip) {
        track(t.copy(clips = t.clips.toMutableList().apply { set(selected, value) }))
        cursor = value.start
    }
    fun select(lane: Int, index: Int, time: Int) {
        row = lane
        selected = index
        cursor = time
    }
    var instruments by rememberSaveable { mutableStateOf(entry=="Instrument") }
    if (instruments) {
        InstrumentEditor(library, r, open, cursor, ::add) { instruments = false }
        return
    }
    var roll by rememberSaveable { mutableStateOf(entry=="Roll") }
    if (roll && c != null && c.source.isEmpty() && (c.notes != null || c.length <= NOTE_LIMIT)) {
        PianoRoll(library, r, selected, c, beat, open, { roll = false }, ::update)
        return
    }
    LaunchedEffect(Unit) { roll = false }
    val maxTime = min(END - 1, maxOf(cursor, a.markers.keys.maxOrNull() ?: 0,
        a.tracks.maxOf { it.clips.maxOfOrNull(Clip::end) ?: 0 }) + 16 * bar)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Playlist", fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        TextButton({
            if (c == null) add(Clip(cursor, bar, steps = 0, notes = emptyList()))
            roll = true
        }, enabled = !multi && !open && (if (c == null) canAdd && cursor <= END - bar else
            c.source.isEmpty() && (c.notes != null || c.length <= NOTE_LIMIT))) { Text("Piano roll") }
        TextButton({ library.history(true); selected = -1; multi=false; picks=emptySet() }, enabled = !open && library.canUndo) { Text("Undo") }
        TextButton({ library.history(false); selected = -1; multi=false; picks=emptySet() }, enabled = !open && library.canRedo) { Text("Redo") }
    }
    if (!open && multi) Tools {
        Tool("Done (${picks.size})") { multi=false; picks=emptySet() }
        Tool("Select lane") { picks=picks+t.clips.indices.map { ClipRef(r,it) } }
        Tool("Select all clips") { picks=a.tracks.flatMapIndexed { i,tr -> tr.clips.indices.map { ClipRef(i,it) } }.toSet() }
        Tool("Clear") { picks=emptySet() }
    } else if (!open) Tools {
        Tool("+ Pattern", canAdd && cursor <= END - bar) { dialog = "Pattern" }
        Tool("Instruments") { instruments = true }
        Tool("+ Audio", canAdd) { dialog = "Audio" }
        Tool("+ Track", a.tracks.size < 64) {
            val n = a.tracks.size
            library.arrange(a.copy(tracks = a.tracks + Track("Track ${n+1}", n % 8)))
            select(n, -1, cursor)
        }
        Tool("Marker", a.markers.size < 512 || cursor in a.markers) { dialog = "Marker" }
        Tool("Select clips") {
            multi=true
            picks=if(c!=null) setOf(ClipRef(r,selected)) else emptySet()
            selected=-1
        }
    } else Text("Stop playback to edit the arrangement.", color = Mint)

    if(!open && !multi && c!=null) {
            Tools {
                Tool("Edit") { dialog = "Edit" }
                if(c.source.isNotEmpty()) p.assets.find { it.hash==c.source }?.let { asset ->
                    Tool("Waveform",asset !in library.missing) { library.openWave(asset,r,selected) }
                }
                Tool("Duplicate", canAdd && c.end <= END - c.length) { add(c.copy(start = c.end)) }
                Tool("Split", canAdd && c.length > 1) {
                    val at = if (cursor in c.start + 1 until c.end) cursor else c.start + c.length / 2
                    track(t.copy(clips = t.clips.toMutableList().apply { removeAt(selected); addAll(selected, c.split(at)) }))
                    selected++
                    cursor = at
                }
                Tool("Copy") { copied = c }
                Tool(if (c.muted) "Unmute" else "Mute") { update(c.copy(muted = !c.muted)) }
                Tool("Cut") {
                    copied=c
                    track(t.copy(clips=t.clips.filterIndexed { i,_ -> i!=selected }))
                    selected=-1
                }
                Tool("Delete") {
                    track(t.copy(clips = t.clips.toMutableList().apply { removeAt(selected) }))
                    selected = -1
                }
            }
    }
    val range=library.playRange
    Timeline(range,p, r, selected, cursor, snap, zoom, scroll, open, beat, waves, multi, picks,
        { delta -> if(c!=null) update(c.resizeBy(delta)) },
        { scroll = it.coerceIn(0f, maxTime.toFloat()) }, { zoom = it.coerceIn(5f, 42f) },
        action={ lane,index,time,action ->
            select(lane,index,time)
            when(action) {
                GridAction.Mix -> dialog="Mixer"
                GridAction.Settings -> dialog="Track"
                GridAction.Insert -> dialog="Insert"
                GridAction.Seek -> library.playRange=PlayRange(time)
                GridAction.Open -> {
                    val clip=a.tracks[lane].clips[index]
                    if(clip.source.isEmpty()) {
                        if(clip.notes!=null || clip.length<=NOTE_LIMIT) roll=true
                        else library.message="Split the pattern before opening the piano roll."
                    } else {
                        val asset=p.assets.find { it.hash==clip.source }
                        if(asset==null || asset in library.missing) library.message="Relink the WAV in Projects."
                        else library.openWave(asset,lane,index)
                    }
                }
            }
        },
        select={ lane,index,time ->
            if(!open) {
                if(multi) {
                    select(lane,-1,time)
                    if(index>=0) {
                        val ref=ClipRef(lane,index)
                        picks=if(ref in picks) picks-ref else picks+ref
                    }
                } else select(lane,index,time)
            }
        }) { lane, index, target, at ->
        val next = a.move(lane, index, target, at)
        library.arrange(next)
        val moved = if (lane == target) index else next.tracks[target].clips.lastIndex
        select(target, moved, next.tracks[target].clips[moved].start)
    }
    if(multi && !open) Tools {
        Tool("Duplicate group",picks.isNotEmpty()) { editGroup(GroupEdit.DUPLICATE) }
        Tool("← Move",picks.isNotEmpty()) { editGroup(GroupEdit.MOVE,-snap) }
        Tool("Move →",picks.isNotEmpty()) { editGroup(GroupEdit.MOVE,snap) }
        Tool(if(picks.any { !a.tracks[it.row].clips[it.index].muted }) "Mute group" else "Unmute group",
            picks.isNotEmpty()) { editGroup(GroupEdit.MUTE) }
        Tool("Delete group",picks.isNotEmpty()) { editGroup(GroupEdit.DELETE) }
    }
    fun zoomAtCursor(next:Float) {
        scroll=(cursor-(cursor-scroll)*zoom/next).coerceIn(0f,maxTime.toFloat())
        zoom=next
    }
    Tools {
        if(!open) Tool("Playback") { dialog="Playback" }
        if(range.active) {
            fun location(step:Int)="${step/bar+1}.${step%bar+1}"
            Text(if(range.end>0) "Loop ${location(range.start)} → ${location(range.end)}"
                else "From ${location(range.start)}",color=Mint)
            if(!open) Tool("Clear range") { library.playRange=PlayRange() }
        }
        Tool("Snap 1/${16 / snap}") { snap = when (snap) { 4 -> 2; 2 -> 1; else -> 4 } }
        Tool("Zoom −", zoom > 5f) { zoomAtCursor(max(5f, zoom / 1.5f)) }
        Tool("Zoom +", zoom < 42f) { zoomAtCursor(min(42f, zoom * 1.5f)) }
        Tool("Start") { scroll = 0f; cursor = 0 }
        Tool("Prev bar",cursor>0) {
            cursor=max(0,cursor-bar)
            scroll=cursor.toFloat()
        }
        Tool("Next bar", cursor <= END - 1 - bar) {
            cursor += bar
            scroll = cursor.toFloat()
        }
    }
    if(!open && a.markers.isNotEmpty()) Tools {
        a.markers.toSortedMap().forEach { (at,name) ->
            Tool("$name · ${at/bar+1}") { cursor=at; scroll=at.toFloat() }
        }
    }
    if (!open && multi) Text("Tap clips across lanes. Group moves use the snap setting. Duplicate preserves spacing.")
    if (!open && !multi) {
        Label("${t.name}   /   BAR ${cursor / bar + 1}   ·   STEP ${cursor % bar + 1}")
        if (c != null) {
            Tools {
                Tool("← Move", c.start >= snap) { update(c.copy(start = c.start - snap)) }
                Tool("Move →", c.end <= END - snap) { update(c.copy(start = c.start + snap)) }
                Tool("Shorten", c.length > 1) { update(c.copy(length = max(1, c.length - snap))) }
                Tool("Extend", c.end <= END - snap) { update(c.copy(length = c.length + snap)) }
                val right = t.clips.indexOfFirst(c::joins)
                Tool("Merge", right >= 0) {
                    val joined = c.copy(length = c.length + t.clips[right].length)
                    track(t.copy(clips = t.clips.toMutableList().apply { set(selected, joined); removeAt(right) }))
                    selected = -1
                }
            }
        }
        Tools {
            Tool("Track settings") { dialog = "Track" }
            copied?.let { value ->
                Tool("Paste", canAdd && cursor <= END - value.length) { add(value.copy(start = cursor)) }
            }
            Tool("Marker", a.markers.size < 512 || cursor in a.markers) { dialog = "Marker" }
        }
        Text("Tap the ruler to set playback start. Tap a track name to mix or hold for settings. Double-tap a clip to edit. Hold empty space to insert or paste. Hold and drag a clip or its selected right edge to move or resize.",
            color = Mist, fontSize = 13.sp)
    }
    val close = { dialog = "" }
    when (dialog) {
        "Pattern", "Edit" -> ClipDialog(if (dialog == "Edit" && c != null) c else Clip(cursor, bar),
            dialog == "Edit", close) { if (dialog == "Edit") update(it) else add(it); close() }
        "Mixer" -> Editor("Track mixer",close,"Done") {
            Text(t.name,color=colors[t.color],fontWeight=FontWeight.Bold)
            Tools {
                FilterChip(t.mute,{ track(t.copy(mute=!t.mute)) },{ Text("Mute") })
                FilterChip(t.solo,{ track(t.copy(solo=!t.solo)) },{ Text("Solo") })
            }
            var gain by remember(t.gain) { mutableFloatStateOf(t.gain.toFloat()) }
            var pan by remember(t.pan) { mutableFloatStateOf(t.pan.toFloat()) }
            Text("Level  ${gain.roundToInt()}%")
            Slider(gain,{gain=it},valueRange=0f..150f,
                onValueChangeFinished={ track(t.copy(gain=gain.roundToInt())) })
            Text("Pan  ${pan.roundToInt()}")
            Slider(pan,{pan=it},valueRange=-100f..100f,
                onValueChangeFinished={ track(t.copy(pan=pan.roundToInt())) })
            Tool("Track settings") { dialog="Track" }
        }
        "Insert" -> Editor("Insert on ${t.name}",close) {
            Text("Bar ${cursor/bar+1}  ·  Step ${cursor%bar+1}")
            copied?.let { clip ->
                Tool("Paste",canAdd && cursor<=END-clip.length) {
                    add(clip.copy(start=cursor))
                    close()
                }
            }
            Tool("New piano roll",canAdd && cursor<=END-bar) {
                add(Clip(cursor,bar,steps=0,notes=emptyList()))
                close()
                roll=true
            }
            Tool("New pattern",canAdd && cursor<=END-bar) { dialog="Pattern" }
            Tool("Audio clip",canAdd) { dialog="Audio" }
        }
        "Playback" -> Editor("Playback range",close) {
            fun choose(start:Int,end:Int=0) {
                library.playRange=PlayRange(start,end)
                close()
            }
            Text("Cursor at bar ${cursor/bar+1}, step ${cursor%bar+1}. Press Play after choosing.")
            TextButton({ choose(cursor) }) { Text("Play from cursor") }
            for(bars in listOf(1,2,4,8)) {
                val end=cursor+bars*bar
                TextButton({ choose(cursor,end) },enabled=end<=END) {
                    Text(if(bars==1) "Loop 1 bar" else "Loop $bars bars")
                }
            }
            c?.let { clip ->
                TextButton({ choose(clip.start,clip.start+clip.length) }) { Text("Loop selected clip") }
            }
            a.markers.keys.filter { it>cursor }.minOrNull()?.let { next ->
                TextButton({ choose(cursor,next) }) { Text("Loop to ${a.markers[next]}") }
            }
            if(cursor>range.start) TextButton({ choose(range.start,cursor) }) {
                Text("Loop from range start to cursor")
            }
            if(range.active) TextButton({ choose(0) }) { Text("Clear range") }
        }
        "Audio" -> Editor("Add WAV clip", close) {
            Text("Attach a 16-bit PCM WAV in Projects, then choose it here.")
            p.assets.forEach { file ->
                TextButton({
                    close()
                    library.waveLength(file) { add(Clip(cursor, min(it, END - cursor), file.hash)) }
                }, enabled = file !in library.missing) { Text(file.name) }
            }
        }
        "Track" -> TrackDialog(a, r, close) { next, lane ->
            library.arrange(next)
            select(lane, -1, cursor)
            close()
        }
        "Marker" -> Editor("Timeline marker", close) {
            var title by rememberSaveable { mutableStateOf(a.markers[cursor] ?: "Intro") }
            OutlinedTextField(title, { title = it.take(40) }, singleLine = true, label = { Text("Section") })
            Tools {
                listOf("Intro", "Verse", "Chorus", "Hook", "Bridge", "Breakdown", "Outro").forEach {
                    name -> Tool(name) { title = name }
                }
            }
            Button({
                library.arrange(a.copy(markers = a.markers + (cursor to title.trim())))
                close()
            }, enabled = title.isNotBlank()) { Text("Set marker") }
            if (cursor in a.markers) TextButton({
                library.arrange(a.copy(markers = a.markers - cursor))
                close()
            }) { Text("Remove marker") }
        }
    }
}

@Composable
internal fun Editor(title: String, close: () -> Unit, dismiss: String = "Cancel", content: @Composable ColumnScope.() -> Unit) {
    AlertDialog(onDismissRequest = close, title = { Text(title) },
        text = { Column(Modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp), content = content) },
        confirmButton = { TextButton(close) { Text(dismiss) } })
}

@Composable
private fun ClipDialog(initial: Clip, editing: Boolean, close: () -> Unit, apply: (Clip) -> Unit) {
    var draft by remember { mutableStateOf(initial) }
    Editor(if (editing) "Edit clip" else "New pattern", close) {
        if (draft.notes == null && draft.source.isEmpty()) {
            Text("16 steps  ·  Tap to toggle")
            repeat(4) { y ->
                Row {
                    repeat(4) { x ->
                        val i = y * 4 + x
                        val bit = 1 shl i
                        val on = draft.steps and bit != 0
                        Box(Modifier.weight(1f).height(46.dp).padding(2.dp)
                            .background(if (on) Mint else Ink, RoundedCornerShape(8.dp))
                            .clickable { draft = draft.copy(steps = draft.steps xor bit) },
                            contentAlignment = Alignment.Center) {
                            Text("${i+1}", color = if (on) Ink else Mist)
                        }
                    }
                }
            }
            Text("MIDI note  ${draft.note}")
            Slider(draft.note.toFloat(), { draft = draft.copy(note = it.roundToInt()) }, valueRange = 0f..127f)
        } else if (draft.source.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(draft.loop, { draft = draft.copy(loop = it) })
                Text("  Repeat source")
            }
        }
        Text("Gain  ${draft.gain}%")
        Slider(draft.gain.toFloat(), { draft = draft.copy(gain = it.roundToInt()) }, valueRange = 0f..150f)
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (draft.notes == null) Switch(draft.reverse, { draft = draft.copy(reverse = it) })
            if (draft.notes == null) Text("  Reverse")
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Switch(draft.fade, { draft = draft.copy(fade = it) })
            Text("  Fade edges")
        }
        Button({ apply(draft) }, enabled = draft.notes != null || draft.steps != 0 || draft.source.isNotEmpty()) {
            Text(if (editing) "Apply" else "Add pattern")
        }
    }
}

@Composable
private fun TrackDialog(a: SongLayout, r: Int, close: () -> Unit, apply: (SongLayout, Int) -> Unit) {
    var t by remember { mutableStateOf(a.tracks[r]) }
    var name by rememberSaveable { mutableStateOf(t.name) }
    var dest by rememberSaveable { mutableIntStateOf(r) }
    var deleting by remember { mutableStateOf(false) }
    Editor("Track settings", close) {
        OutlinedTextField(name, { name = it.take(40) }, singleLine = true, label = { Text("Track name") })
        Tools {
            colors.forEachIndexed { i, color ->
                Box(Modifier.size(42.dp).background(color, RoundedCornerShape(10.dp))
                    .clickable { t = t.copy(color = i) }, contentAlignment = Alignment.Center) {
                    if (i == t.color) Text("✓", color = Ink)
                }
            }
        }
        Tools {
            FilterChip(t.mute, { t = t.copy(mute = !t.mute) }, { Text("Mute") })
            FilterChip(t.solo, { t = t.copy(solo = !t.solo) }, { Text("Solo") })
        }
        Text("Level  ${t.gain}%")
        Slider(t.gain.toFloat(), { t = t.copy(gain = it.roundToInt()) }, valueRange = 0f..150f)
        Text("Pan  ${t.pan}")
        Slider(t.pan.toFloat(), { t = t.copy(pan = it.roundToInt()) }, valueRange = -100f..100f)
        Tools {
            Tool("Up", dest > 0) { dest-- }
            Text("Track ${dest+1}")
            Tool("Down", dest < a.tracks.lastIndex) { dest++ }
        }
        Button({
            val order = a.tracks.indices.toMutableList().apply { add(dest,removeAt(r)) }
            apply(a.reorder(order,a.tracks.toMutableList().apply { set(r,t.copy(name=name.trim())) }),dest)
        }, enabled = name.isNotBlank()) { Text("Apply") }
        if (a.tracks.size > 1) TextButton({
            if (!deleting) deleting = true
            else apply(a.reorder(a.tracks.indices.filter { it!=r }), 0)
        }) { Text(if (deleting) "Confirm removal with clips" else "Remove track") }
    }
}

private enum class GridAction { Mix, Settings, Insert, Open, Seek }

@Composable
private fun Timeline(
    range:PlayRange, project: Project, lane: Int, index: Int, cursor: Int, snap: Int, zoom: Float, scroll: Float,
    open: Boolean, beat: Double, waves:Map<String,SampleMap>, multi:Boolean, picks:Set<ClipRef>,
    resize:(Int)->Unit, pan: (Float) -> Unit, scale: (Float) -> Unit,
    action:(Int,Int,Int,GridAction)->Unit,
    select: (Int, Int, Int) -> Unit, move: (Int, Int, Int, Int) -> Unit
) {
    val a = project.arrangement
    val d = LocalDensity.current.density
    val header = 78f * d
    val top = 45f * d
    val h = 64f * d
    val bar = project.beats * 4
    val unit = zoom * d
    val currentScroll by rememberUpdatedState(scroll)
    val currentZoom by rememberUpdatedState(zoom)
    var drag by remember { mutableStateOf(Offset.Zero) }
    var origin by remember(a,open,multi,snap,index,lane) { mutableStateOf<Offset?>(null) }
    var resizing by remember { mutableStateOf(false) }
    fun snappedDelta()=(drag.x/(d*currentZoom*snap)).roundToInt()*snap
    val onAction by rememberUpdatedState(action)
    val onSelect by rememberUpdatedState(select)
    val onResize by rememberUpdatedState(resize)
    val sections=remember(a.markers) { a.markers.toSortedMap().entries.toList() }
    fun laneAt(point: Offset) = floor((point.y - top) / h).toInt().coerceIn(a.tracks.indices)
    fun time(point: Offset) = currentScroll + (point.x - header) / (currentZoom * d)
    fun hit(point: Offset) = if (point.x < header || point.y < top) -1 else
        a.tracks[laneAt(point)].clips.indexOfLast { time(point) >= it.start && time(point) < it.end }
    fun snapped(step: Float) = ((step / snap).roundToInt() * snap).coerceIn(0, END - 1)
    val paint = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG) }
    Canvas(Modifier.fillMaxWidth().height((45 + 64 * a.tracks.size).dp)
        .background(Panel, RoundedCornerShape(12.dp))
        .semantics { contentDescription = "Timeline, ${a.tracks.size} tracks, ${a.tracks.sumOf { it.clips.size }} clips" }
        .pointerInput(a,snap,lane,cursor,open,multi) {
            fun tap(pt:Offset,double:Boolean) {
                if(open) return
                val row=if(pt.y<top) lane else laneAt(pt)
                val i=hit(pt)
                val at=if(pt.x<header) cursor else snapped(time(pt))
                when {
                    multi -> onSelect(row,i,at)
                    pt.x<header && pt.y>=top -> onAction(row,-1,at,GridAction.Mix)
                    pt.y<top && pt.x>=header -> onAction(row,-1,at,GridAction.Seek)
                    double && i>=0 -> onAction(row,i,at,GridAction.Open)
                    else -> onSelect(row,i,at)
                }
            }
            detectTapGestures(onDoubleTap={tap(it,true)},onTap={tap(it,false)})
        }
        .pointerInput(a, snap, open,multi,index,lane,cursor) {
            if (!open && !multi) detectDragGesturesAfterLongPress(
                onDragStart = { point ->
                    val i=hit(point)
                    if(point.y>=top && i<0) {
                        val headerPress=point.x<header
                        onAction(laneAt(point),-1,if(headerPress) cursor else snapped(time(point)),
                            if(headerPress) GridAction.Settings else GridAction.Insert)
                    } else if(i>=0) {
                        val r=laneAt(point)
                        val clip=a.tracks[r].clips[i]
                        resizing=r==lane && i==index && (clip.end-time(point))*currentZoom <= min(16f,clip.length*currentZoom*.35f)
                        drag=Offset.Zero
                        origin=point
                    }
                },
                onDragCancel = { origin = null; drag = Offset.Zero },
                onDragEnd = {
                    origin?.let { from ->
                        val r = laneAt(from)
                        val i = hit(from)
                        if(i>=0 && resizing) onResize(snappedDelta())
                        else if (i >= 0) move(r, i, laneAt(from + drag),
                            snapped(a.tracks[r].clips[i].start + drag.x / (d * currentZoom)))
                    }
                    origin = null
                    drag = Offset.Zero
                }
            ) { change, delta -> if (origin != null) { change.consume(); drag += delta } }
        }
        .pointerInput(a, open) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                var distance = Offset.Zero
                var active = false
                var x = currentScroll
                var z = currentZoom
                do {
                    val event = awaitPointerEvent()
                    if (origin != null || event.changes.any { it.isConsumed }) break
                    val delta = event.calculatePan()
                    distance += delta
                    if (event.changes.size >= 2 || abs(distance.x) > viewConfiguration.touchSlop) active = true
                    if (active) {
                        val next = (z * event.calculateZoom()).coerceIn(5f, 42f)
                        val center = (event.calculateCentroid().x - header).coerceAtLeast(0f)
                        if (center.isFinite()) {
                            x = max(0f, x + center / (d * z) - (center + delta.x) / (d * next))
                            z = next
                            pan(x)
                            scale(z)
                        }
                        event.changes.forEach { it.consume() }
                    }
                } while (event.changes.any { it.pressed })
            }
        }) {
        fun text(label: String, x: Float, y: Float, color: Color, font: Float = 12f) {
            paint.color = color.toArgb()
            paint.textSize = font * d
            paint.isFakeBoldText = true
            drawContext.canvas.nativeCanvas.drawText(label, x, y, paint)
        }
        val x0 = if (open) {
            val width = max(1f, (size.width - header) / unit)
            floor(beat * 4 / width).toFloat() * width
        } else scroll
        fun x(step: Int) = header + (step - x0) * unit
        drawRect(Panel, size=Size(size.width,top))
        if(range.active) {
            val left=max(header,x(range.start))
            val right=if(range.end==0) size.width else min(size.width,x(range.end))
            if(right>left) drawRect(Mint,Offset(left,0f),Size(right-left,4*d))
        }
        text("BAR", 10*d, 31*d, Mint)
        a.tracks.forEachIndexed { i, track ->
            val y = top + h * i
            val color = colors[track.color]
            drawRect(Panel, Offset(0f,y), Size(header,h))
            if (i == lane) drawRect(color.copy(alpha = .18f), Offset(0f,y), Size(size.width,h))
            drawRect(color, Offset(0f,y+4*d), Size(3*d,h-8*d))
            text(track.name.take(9), 8*d, y+25*d, color)
            text(when { track.mute -> "MUTE"; track.solo -> "SOLO"; else -> "0${i+1}".takeLast(2) },
                8*d, y+44*d, Mist, 10f)
            drawLine(Ink, Offset(0f,y), Offset(size.width,y), d)
        }
        val selectionColor = if (Panel.luminance()>.5f) Color.Black else Color.White
        val canvas = drawContext.canvas
        canvas.save()
        canvas.clipRect(header, 0f, size.width, size.height)
        for (s in (x0.toInt()/bar*bar)..(x0 + size.width / unit + 1).toInt()) {
            if (s % bar == 0 && s / bar % 2 == 1)
                drawRect(Mist.copy(.055f),Offset(x(s),top),Size(unit*bar,size.height-top))
            if (s % 4 != 0 && zoom < 12) continue
            val major = s % bar == 0
            drawLine(Mist.copy(alpha = if (major) .4f else if (s%4==0) .18f else .07f),
                Offset(x(s),top), Offset(x(s),size.height), d)
            if (major && (s/bar) % ceil(32*d/(bar*unit)).toInt().coerceAtLeast(1)==0)
                text("${s / bar + 1}", x(s)+4*d, 37*d, Mist, 12f)
        }
        sections.forEachIndexed { i,(at,label) ->
            val start=max(header,x(at))
            val end=min(size.width,sections.getOrNull(i+1)?.let { x(it.key) } ?: size.width)
            if(end>start) {
                val tint=colors[label.lowercase().hashCode().and(7)]
                drawRect(tint.copy(.22f),Offset(start,0f),Size(end-start,20*d))
                drawRect(tint,Offset(start,18*d),Size(end-start,2*d))
                canvas.save()
                canvas.clipRect(start,0f,end,18*d)
                text(label,start+4*d,14*d,tint)
                canvas.restore()
            }
        }
        a.tracks.forEachIndexed { i, track ->
            track.clips.forEachIndexed clips@{ j, clip ->
                val moving = origin?.let { laneAt(it) == i && hit(it) == j } == true
                val dx = if (moving && !resizing) drag.x else 0f
                val shown=if(moving && resizing) clip.resizeBy(snappedDelta()) else clip
                val left = x(clip.start) + dx
                val right = x(shown.end) + dx
                if (right <= header || left >= size.width) return@clips
                val y = top + i*h + 5*d + if (moving && !resizing) drag.y else 0f
                val w = max(1f, right-left-2*d)
                val color = colors[track.color].copy(alpha = if (clip.muted || track.mute) .32f else .93f)
                val radius = CornerRadius(6*d)
                drawRoundRect(color, Offset(left,y), Size(w,h-10*d), radius)
                if ((lane == i && j == index) || ClipRef(i,j) in picks) drawRoundRect(selectionColor, Offset(left,y), Size(w,h-10*d),
                    radius, style = androidx.compose.ui.graphics.drawscope.Stroke(2*d))
                canvas.save()
                canvas.clipRect(left,y,left+w,y+h)
                val title = if (clip.notes != null) "Piano roll" else if (clip.source.isEmpty()) "Pattern · ${clip.note}" else
                    project.assets.find { it.hash == clip.source }?.name ?: "Missing"
                text(title, max(header,left)+6*d, y+19*d, Ink)
                if (clip.notes != null) {
                    for (n in clip.notes) {
                        val nx = left + (n.tick / STEP.toFloat() - clip.offset) * unit
                        val ny = y + (27 + (11 - n.key % 12) * 1.7f) * d
                        drawRect(Ink, Offset(nx, ny), Size(max(d, n.duration.toFloat() / STEP * unit - d), 2*d))
                    }
                } else if (clip.source.isEmpty()) {
                    val first = max(0, floor((header-left)/unit).toInt())
                    val last = min(clip.length, first + (size.width/unit).toInt()+2)
                    for (k in first until last) {
                        val bit = (k + clip.offset) % 16
                        if ((clip.steps and (1 shl (if (clip.reverse) 15-bit else bit))) != 0)
                            drawRect(Ink, Offset(left+k*unit+2*d, y+30*d), Size(max(1f,unit-3*d), 14*d))
                    }
                } else {
                    val wave=waves[clip.source]
                    if(wave==null) text("WAV",max(header,left)+6*d,y+41*d,Ink,10f)
                    else {
                        var px=max(left,header)
                        val stop=min(size.width,right)
                        while(px<stop) {
                            val to=min(stop,px+2*d)
                            val peak=wave.clipPeak(clip,(px-left).toDouble()/unit,(to-left).toDouble()/unit,project.bpm)
                            val amp=max(d*.6f,peak*12*d)
                            drawLine(Ink,Offset(px,y+37*d-amp),Offset(px,y+37*d+amp),1.5f*d)
                            px=to
                        }
                    }
                }
                if(lane==i && j==index && w>16*d)
                    drawRoundRect(Ink,Offset(left+w-7*d,y+12*d),Size(3*d,30*d),CornerRadius(d))
                canvas.restore()
            }
        }
        val pos = if (open) header + (beat.toFloat()*4 - x0) * unit else x(cursor)
        drawLine(Ink, Offset(pos,22*d), Offset(pos,size.height), 4*d)
        drawLine(Mint, Offset(pos,22*d), Offset(pos,size.height), 2*d)
        drawCircle(Mint, 5*d, Offset(pos,22*d))
        canvas.restore()
    }
}
