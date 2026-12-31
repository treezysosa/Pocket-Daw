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
        }, enabled = !open && (if (c == null) canAdd && cursor <= END - bar else
            c.source.isEmpty() && (c.notes != null || c.length <= NOTE_LIMIT))) { Text("Piano roll") }
        TextButton({ library.history(true); selected = -1 }, enabled = !open && library.canUndo) { Text("Undo") }
        TextButton({ library.history(false); selected = -1 }, enabled = !open && library.canRedo) { Text("Redo") }
    }
    if (!open) Tools {
        Tool("+ Pattern", canAdd && cursor <= END - bar) { dialog = "Pattern" }
        Tool("Instruments") { instruments = true }
        Tool("+ Audio", canAdd) { dialog = "Audio" }
        Tool("+ Track", a.tracks.size < 64) {
            val n = a.tracks.size
            library.arrange(a.copy(tracks = a.tracks + Track("Track ${n+1}", n % 8)))
            select(n, -1, cursor)
        }
        Tool("Marker", a.markers.size < 512 || cursor in a.markers) { dialog = "Marker" }
    } else Text("Stop playback to edit the arrangement.", color = Mint)

    Timeline(p, r, selected, cursor, snap, zoom, scroll, open, beat,
        { scroll = it.coerceIn(0f, maxTime.toFloat()) }, { zoom = it.coerceIn(5f, 42f) },
        ::select) { lane, index, target, at ->
        val next = a.move(lane, index, target, at)
        library.arrange(next)
        val moved = if (lane == target) index else next.tracks[target].clips.lastIndex
        select(target, moved, next.tracks[target].clips[moved].start)
    }
    Tools {
        Tool("Snap 1/${16 / snap}") { snap = when (snap) { 4 -> 2; 2 -> 1; else -> 4 } }
        Tool("Zoom −", zoom > 5f) { zoom = max(5f, zoom / 1.5f) }
        Tool("Zoom +", zoom < 42f) { zoom = min(42f, zoom * 1.5f) }
        Tool("Start") { scroll = 0f; cursor = 0 }
        Tool("Next bar", cursor <= END - 1 - bar) {
            cursor += bar
            scroll = cursor.toFloat()
        }
    }
    if (!open) {
        Label("${t.name}   /   BAR ${cursor / bar + 1}   ·   STEP ${cursor % bar + 1}")
        if (c != null) {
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
                Tool("Delete") {
                    track(t.copy(clips = t.clips.toMutableList().apply { removeAt(selected) }))
                    selected = -1
                }
            }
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
        Text("Tap a lane to place the cursor. Hold and drag a clip to move it. Swipe the grid to scroll or pinch to zoom.",
            color = Mist, fontSize = 13.sp)
    }
    val close = { dialog = "" }
    when (dialog) {
        "Pattern", "Edit" -> ClipDialog(if (dialog == "Edit" && c != null) c else Clip(cursor, bar),
            dialog == "Edit", close) { if (dialog == "Edit") update(it) else add(it); close() }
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

@Composable
private fun Timeline(
    project: Project, lane: Int, index: Int, cursor: Int, snap: Int, zoom: Float, scroll: Float,
    open: Boolean, beat: Double, pan: (Float) -> Unit, scale: (Float) -> Unit,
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
    var origin by remember { mutableStateOf<Offset?>(null) }
    fun laneAt(point: Offset) = floor((point.y - top) / h).toInt().coerceIn(a.tracks.indices)
    fun time(point: Offset) = currentScroll + (point.x - header) / (currentZoom * d)
    fun hit(point: Offset) = if (point.x < header || point.y < top) -1 else
        a.tracks[laneAt(point)].clips.indexOfLast { time(point) >= it.start && time(point) < it.end }
    fun snapped(step: Float) = ((step / snap).roundToInt() * snap).coerceIn(0, END - 1)
    val paint = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG) }
    Canvas(Modifier.fillMaxWidth().height((45 + 64 * a.tracks.size).dp)
        .background(Panel, RoundedCornerShape(12.dp))
        .semantics { contentDescription = "Timeline, ${a.tracks.size} tracks, ${a.tracks.sumOf { it.clips.size }} clips" }
        .pointerInput(a, snap, lane, cursor) {
            detectTapGestures { pt ->
                select(if (pt.y < top) lane else laneAt(pt), hit(pt),
                    if (pt.x < header) cursor else snapped(time(pt)))
            }
        }
        .pointerInput(a, snap, open) {
            if (!open) detectDragGesturesAfterLongPress(
                onDragStart = { if (hit(it) >= 0) origin = it },
                onDragCancel = { origin = null; drag = Offset.Zero },
                onDragEnd = {
                    origin?.let { from ->
                        val r = laneAt(from)
                        val i = hit(from)
                        if (i >= 0) move(r, i, laneAt(from + drag),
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
        a.markers.forEach { (at, label) -> text("▸ $label", x(at)+2*d, 16*d, Lilac) }
        a.tracks.forEachIndexed { i, track ->
            track.clips.forEachIndexed clips@{ j, clip ->
                val moving = origin?.let { laneAt(it) == i && hit(it) == j } == true
                val dx = if (moving) drag.x else 0f
                val left = x(clip.start) + dx
                val right = x(clip.end) + dx
                if (right <= header || left >= size.width) return@clips
                val y = top + i*h + 5*d + if (moving) drag.y else 0f
                val w = max(1f, right-left-2*d)
                val color = colors[track.color].copy(alpha = if (clip.muted || track.mute) .32f else .93f)
                val radius = CornerRadius(6*d)
                drawRoundRect(color, Offset(left,y), Size(w,h-10*d), radius)
                if (lane == i && j == index) drawRoundRect(selectionColor, Offset(left,y), Size(w,h-10*d),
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
                } else text(if (clip.loop) "WAV  ·  LOOP" else "WAV", max(header,left)+6*d, y+41*d, Ink, 10f)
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
