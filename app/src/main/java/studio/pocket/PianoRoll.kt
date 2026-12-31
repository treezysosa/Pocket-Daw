package studio.pocket

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.*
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

private val grids = linkedMapOf("1/16" to 240, "1/8" to 480, "1/4" to 960,
    "1/8T" to 320, "1/16T" to 160, "1/32" to 120, "Free" to 1)
private val lanes = listOf("Velocity", "Pitch bend", "Modulation", "Pressure")

private fun Note.value(lane: Int) = when (lane) {
    1 -> (bend + 8192) / 16383f
    2 -> modulation / 127f
    3 -> pressure / 127f
    else -> velocity / 127f
}

private fun Note.expression(lane: Int, value: Float): Note {
    val v = (value * 127).roundToInt()
    return when (lane) {
        1 -> copy(bend = (value * 16383).roundToInt() - 8192)
        2 -> copy(modulation = v)
        3 -> copy(pressure = v)
        else -> copy(velocity = max(1, v))
    }
}

@Composable
internal fun PianoRoll(library: Library, row: Int, index: Int, clip: Clip, beat: Double,
                       open: Boolean, exit: () -> Unit, save: (Clip) -> Unit) {
    BackHandler(onBack = exit)
    val p = library.current
    val notes = remember(clip) { clip.rollNotes() }
    val auditionNote = rememberPreview(library, open)
    var mode by rememberSaveable { mutableStateOf("Draw") }
    var gridName by rememberSaveable { mutableStateOf("1/16") }
    val grid = grids.getValue(gridName)
    val step = if (grid == 1) 60 else grid
    var selected by remember { mutableStateOf(emptySet<Int>()) }
    var clipboard by remember { mutableStateOf(emptyList<Note>()) }
    var dialog by rememberSaveable { mutableStateOf("") }
    var root by rememberSaveable { mutableIntStateOf(0) }
    var scale by rememberSaveable { mutableStateOf("Major") }
    var custom by rememberSaveable { mutableStateOf("024579B") }
    val intervals = scales[scale] ?: custom
    var lock by rememberSaveable { mutableStateOf(false) }
    var ghost by rememberSaveable { mutableStateOf(true) }
    var low by rememberSaveable { mutableIntStateOf(((notes.firstOrNull()?.key ?: 60) - 2).coerceIn(0, 115)) }
    var left by rememberSaveable { mutableIntStateOf(0) }
    var span by rememberSaveable { mutableIntStateOf(PPQ * 4) }
    var lane by rememberSaveable { mutableIntStateOf(0) }
    var length by rememberSaveable { mutableIntStateOf(STEP) }
    var exportType by rememberSaveable { mutableIntStateOf(1) }
    var insert by rememberSaveable { mutableIntStateOf(0) }
    val advanced = LocalAdvanced.current
    var details by rememberSaveable(advanced) { mutableStateOf(advanced) }
    val chosen = selected.mapNotNull(notes::getOrNull)
    val maxTick = min(MAX_TICK.toLong(), (END - clip.start) * STEP.toLong()).toInt()
    val position = ((beat * PPQ) - clip.start * STEP.toLong()).toLong()
    val first = if (open && position in 0L until maxTick.toLong()) position.toInt() / span * span else left
    val ghosts = remember(p.arrangement, row, index, ghost) {
        if (!ghost) emptyList() else buildList {
            p.arrangement.tracks.forEachIndexed { r, track ->
                track.clips.forEachIndexed other@{ i, other ->
                    if (r == row && i == index || other.source.isNotEmpty() || other.muted ||
                        other.notes == null && other.length > NOTE_LIMIT || size >= NOTE_LIMIT) return@other
                    val diff = (other.start - clip.start) * STEP.toLong()
                    for (n in other.rollNotes()) {
                        if (diff + n.tick >= 0 && diff + n.end <= MAX_TICK)
                            add(n.copy(tick = (diff + n.tick).toInt()))
                        if (size >= NOTE_LIMIT) break
                    }
                }
            }
        }
    }
    val template = remember(notes) { notes.firstOrNull()?.takeIf { first ->
        first.voice != 0 && notes.all { it.voice == first.voice }
    } }
    fun inherit(n: Note) = if (template == null || n.voice != 0) n else
        n.copy(voice = template.voice, channel = template.channel, pan = template.pan)
    fun allowed(key: Int) = key in 0..127 && (!lock || inScale(key, root, intervals))
    fun hear(n: Note) {
        auditionNote(p.arrangement.tracks[row].patch, inherit(n))
    }
    fun commit(next: List<Note>, selection: Set<Int>) {
        if (open) return
        if (next.size > NOTE_LIMIT || next.any { it.end > maxTick }) {
            library.message = "Clip exceeds the note or timeline limit."
            return
        }
        selected = selection
        save(clip.withNotes(next))
    }
    fun replace(i: Int, n: Note) {
        if (n.key != notes[i].key && !allowed(n.key)) return
        commit(notes.toMutableList().apply { set(i, n) }, setOf(i))
        hear(n)
    }
    fun transform(fn: (Note) -> Note) {
        commit(notes.mapIndexed { i, n -> if (i in selected) fn(n) else n }, selected)
    }
    fun append(values: List<Note>) {
        if (values.isEmpty()) return
        commit(notes + values, (notes.size until notes.size + values.size).toSet())
    }
    fun paste(at: Int, values: List<Note>) {
        val offset = at - values.minOf { it.tick }
        if (values.any { it.end + offset > maxTick || !allowed(it.key) }) {
            library.message = "Selection exceeds the timeline or scale. Move it earlier or unlock the scale."
            return
        }
        append(values.map { it.copy(tick = it.tick + offset) })
    }
    val importer = rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if (uri != null) library.importMidi(uri) { events ->
            if (events.maxOf { it.end } <= maxTick && events.size + notes.size <= NOTE_LIMIT) {
                append(events)
                low = (events.first().key - 2).coerceIn(0, 115)
                left = events.first().tick / span * span
                selected = emptySet()
            } else library.message = "MIDI exceeds the clip or timeline limit."
        }
    }
    val exporter = rememberLauncherForActivityResult(CreateDocument("audio/midi")) { uri ->
        if (uri != null) library.exportMidi(uri, notes, exportType)
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        TextButton(exit) { Text("‹ Playlist") }
        Text("Piano roll", Modifier.weight(1f), fontSize = 19.sp, fontWeight = FontWeight.Bold)
        TextButton({ dialog = "Chord" }, enabled = !open && chosen.size <= 1) { Text("Chord") }
        TextButton({ dialog = "MIDI" }, enabled = !open) { Text("MIDI") }
    }
    if (!open) Tools {
        listOf("Draw", "Select", "Erase").forEach { name ->
            FilterChip(mode == name, { mode = name }, { Text(name) },
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Mint, selectedLabelColor = Ink))
        }
        Tool(gridName) { dialog = "Snap" }
        Tool("Undo", library.canUndo) { selected = emptySet(); library.history(true) }
        Tool("Redo", library.canRedo) { selected = emptySet(); library.history(false) }
    }
    Tools {
        Tool("Oct −", low > 0) { low = max(0, low - 12) }
        Tool("Oct +", low < 115) { low = min(115, low + 12) }
        Tool("${pitchNames[root]} $scale${if (lock) " · locked" else ""}") { dialog = "Scale" }
        Tool("Zoom +", span > PPQ) { span /= 2 }
        Tool("Zoom −", span < PPQ * 16) { span *= 2 }
    }
    RollGrid(notes, ghosts, selected, first, span, low, lane, root, intervals, position,
        open, mode, grid, length, insert, p.beats, ::allowed, ::hear,
        { i, n -> replace(i, n) },
        { n -> append(listOf(inherit(n))); hear(n) },
        { i ->
            if (mode == "Erase") commit(notes.filterIndexed { j, _ -> j != i }, emptySet())
            else {
                selected = if (mode != "Select") setOf(i) else if (i in selected) selected - i else selected + i
                hear(notes[i])
            }
        }, { insert = it })
    Tools {
        Tool("‹", left > 0 && !open) { left = max(0, left - span); insert = left }
        Text("Beat ${first / PPQ + 1}   ·   ${notes.size} notes", fontSize = 13.sp)
        Tool("›", !open && left + span < maxTick) { left += span; insert = left }
        Tool(lanes[lane]) { lane = (lane + 1) % lanes.size }
    }
    if (!open) {
        if (chosen.isNotEmpty()) {
            Label(if (chosen.size == 1) chosen.first().let {
                "${pitchLabel(it.key)}   ·   ${it.duration} ticks   ·   Velocity ${it.velocity}"
            } else "${chosen.size} notes selected")
            Tools {
                Tool("Tools") { dialog = "Note tools" }
                Tool("Shorter") { transform { it.copy(duration = max(1, it.duration - step)) } }
                Tool("Longer", chosen.all { it.end + step <= maxTick }) { transform { it.copy(duration = it.duration + step) } }
                Tool("Quantize", grid > 1) { transform { it.quantize(grid) } }
                Tool("Duplicate") { paste(chosen.maxOf { it.end }, chosen) }
                Tool("Copy") { clipboard = chosen }
                Tool("Mute / unmute") { transform { it.copy(muted = !it.muted) } }
                Tool("Delete") { commit(notes.filterIndexed { i, _ -> i !in selected }, emptySet()) }
            }
            if (details) Tools {
                for (delta in listOf(-12, -1, 1, 12)) {
                    Tool(if (delta > 0) "+$delta" else "$delta", chosen.all { allowed(it.key + delta) }) {
                        transform { it.copy(key = it.key + delta) }
                    }
                }
                Tool("Earlier", chosen.all { it.tick >= step }) { transform { it.copy(tick = it.tick - step) } }
                Tool("Later", chosen.all { it.end + step <= maxTick }) { transform { it.copy(tick = it.tick + step) } }
                Tool("Legato") {
                    val starts = chosen.map { it.tick }.distinct().sorted()
                    val ends = starts.zipWithNext().toMap()
                    transform { n -> ends[n.tick]?.let { n.copy(duration = it - n.tick) } ?: n }
                }
            }
        }
        Tools {
            Tool("All") { selected = notes.indices.toSet(); mode = "Select" }
            Tool("Clear selection") { selected = emptySet() }
            Tool("Paste", clipboard.isNotEmpty()) { paste(insert, clipboard) }
            Tool(if (details) "Less" else "More edits") { details = !details }
        }
        if (details) Tools {
            Tool("Length $length") { dialog = "Length" }
            Tool(if (ghost) "Hide ghosts" else "Show ghosts") { ghost = !ghost }
        }
        Text("Tap to draw or preview. Drag a note to move it, or drag its right edge to resize. Tap the ruler to place the paste cursor. Tap a lane bar to change its value.",
            color = Mist, fontSize = 13.sp)
    }
    val close = { dialog = "" }
    when (dialog) {
        "Chord" -> Editor("Add chord", close) {
            val selectedNote = chosen.singleOrNull()
            var pitch by rememberSaveable { mutableIntStateOf((low+2).coerceAtMost(127)) }
            val anchor = selectedNote ?: if (insert <= maxTick-length)
                inherit(Note(insert,length,pitch)) else null
            if (selectedNote == null) Tools {
                Tool("−", pitch > 0) { pitch-- }
                Text(pitchLabel(pitch))
                Tool("+", pitch < 127) { pitch++ }
            }
            if (anchor == null) Text("Move the cursor earlier in the timeline.")
            else {
                Text("${pitchLabel(anchor.key)} · ${anchor.duration} ticks · ${if (selectedNote == null) "At cursor" else "From selection"}")
                Text("Only missing tones are added. Scale lock and note limits apply.")
                shapes.keys.drop(1).chunked(2).forEach { pair ->
                    Row {
                        pair.forEach { shape ->
                            val additions = chordAdditions(notes,anchor,shape,root,intervals,lock)
                            Box(Modifier.weight(1f)) {
                                Tool(shape, !open && additions.isNotEmpty()) {
                                    val full = voicing(anchor.key,shape,root,intervals,lock,0,false)
                                    val next = notes + additions
                                    val group = next.indices.filter { i ->
                                        val n = next[i]
                                        n.tick == anchor.tick && n.channel == anchor.channel &&
                                            n.voice == anchor.voice && n.key in full
                                    }
                                    commit(next,group.toSet())
                                    close()
                                }
                            }
                        }
                    }
                }
            }
        }
        "Note tools" -> Editor("Note tools", close) {
            Text("Apply to the selection. Strum and arpeggiate spread notes that start together.")
            for (edit in PhraseEdit.entries) {
                OutlinedButton({
                    try {
                        val result = edit.applyTo(chosen, step)
                        val changes = selected.zip(result).toMap()
                        commit(notes.mapIndexed { i, n -> changes[i] ?: n }, selected)
                        close()
                    } catch (_: IllegalArgumentException) {
                        library.message = "Select notes within the clip duration limit."
                    }
                }, enabled = chosen.isNotEmpty()) { Text(edit.label) }
            }
        }
        "Snap", "Length" -> Editor(dialog, close) {
            grids.forEach { (name, ticks) ->
                if (dialog == "Snap" || ticks > 1) TextButton({
                    if (dialog == "Snap") gridName = name else length = ticks
                    close()
                }) { Text(name) }
            }
        }
        "Scale" -> Editor("Key and scale", close) {
            Row(Modifier.fillMaxWidth().clickable { lock = !lock },
                verticalAlignment = Alignment.CenterVertically) {
                Switch(lock, null)
                Spacer(Modifier.width(10.dp))
                Text("Scale lock")
            }
            Tools { pitchNames.forEachIndexed { i, name -> Tool(if (i == root) "✓ $name" else name) { root = i } } }
            Tools { (scales.keys + "Custom").forEach { name -> Tool(name) { scale = name } } }
            Text("${pitchNames[root]} $scale", color = Mint)
            if (scale == "Custom") Tools {
                repeat(12) { i ->
                    val digit = i.digitToChar(16)
                    FilterChip(digit in custom, {
                        if (digit !in custom) custom += digit
                        else if (custom.length > 1) custom = custom.replace(digit.toString(), "")
                    }, { Text(pitchNames[(root + i) % 12]) })
                }
            }
            Button(close) { Text("Done") }
        }
        "MIDI" -> Editor("Clip MIDI", close) {
            Text("Merge a type 0 or 1 file at the start of this clip. Playback uses the project tempo.")
            Button({ close(); importer.launch(arrayOf("*/*")) }) { Text("Import MIDI") }
            for (type in 0..1) OutlinedButton({
                exportType = type
                close()
                exporter.launch("${p.name.replace('/', '_')}-type$type.mid")
            }, enabled = notes.any { !it.muted }) { Text("Export type $type") }
        }
    }
}

@Composable
private fun RollGrid(
    notes: List<Note>, ghosts: List<Note>, selected: Set<Int>, left: Int, span: Int,
    low: Int, lane: Int, root: Int, intervals: String, position: Long, open: Boolean,
    mode: String, grid: Int, length: Int, insert: Int, beats: Int, allowed: (Int) -> Boolean,
    hear: (Note) -> Unit, change: (Int, Note) -> Unit, draw: (Note) -> Unit,
    select: (Int) -> Unit, cursor: (Int) -> Unit
) {
    val d = LocalDensity.current.density
    val keys = 48 * d
    val row = 24 * d
    val header = 26 * d
    val bottom = header + row * 13
    val top = low + 12
    val paint = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG) }
    var dragging by remember { mutableIntStateOf(-1) }
    var draft by remember { mutableStateOf<Note?>(null) }
    fun key(y: Float) = top - floor((y - header) / row).toInt()
    fun tick(x: Float, width: Float) = left + ((x - keys) * span / (width - keys)).toInt()
    fun hit(point: Offset, width: Float): Int {
        val time = tick(point.x, width)
        return notes.indexOfLast { it.key == key(point.y) && time in it.tick until it.end }
    }
    val currentDraw by rememberUpdatedState(draw)
    val currentChange by rememberUpdatedState(change)
    val currentSelect by rememberUpdatedState(select)
    val valid by rememberUpdatedState(allowed)
    val view = listOf(notes, left, span, low, mode, grid, open, length, lane, selected)
    Canvas(Modifier.fillMaxWidth().height(414.dp).background(Panel, RoundedCornerShape(8.dp))
        .semantics { contentDescription = "Note grid, ${notes.size} notes" }
        .pointerInput(view) {
            if (!open) detectTapGestures { point ->
                val width = size.width.toFloat()
                val time = tick(point.x, width)
                val pitch = key(point.y)
                when {
                    point.x < keys -> if (pitch in 0..127 && point.y in header..bottom)
                        hear(Note(0, STEP, pitch))
                    point.y < header -> cursor(snapTick(time, grid).coerceIn(0, MAX_TICK - 1))
                    point.y >= bottom -> {
                        val candidates = notes.indices.filter { notes[it].tick in left until left + span }
                        val i = candidates.minWithOrNull(compareBy<Int>({ abs(notes[it].tick - time) }, { it !in selected }))
                        if (i != null) {
                            val v = ((size.height - point.y) / (size.height - bottom)).coerceIn(0f, 1f)
                            currentChange(i, notes[i].expression(lane, v))
                        }
                    }
                    else -> {
                        val i = hit(point, width)
                        if (i >= 0) currentSelect(i)
                        else if (mode == "Draw" && valid(pitch)) {
                            val start = (time / grid * grid).coerceIn(0, MAX_TICK - length)
                            currentDraw(Note(start, length, pitch))
                        }
                    }
                }
            }
        }
        .pointerInput(view) {
            if (open || mode == "Erase") return@pointerInput
            var delta = Offset.Zero
            var resize = false
            detectDragGestures(
                onDragStart = { pt ->
                    dragging = if (pt.x >= keys && pt.y in header..bottom) hit(pt, size.width.toFloat()) else -1
                    val n = notes.getOrNull(dragging)
                    if (n != null) resize = tick(pt.x, size.width.toFloat()) >= n.tick + n.duration * .7f
                    delta = Offset.Zero
                },
                onDragCancel = { draft = null; dragging = -1 },
                onDragEnd = {
                    val next = draft
                    if (next != null && dragging in notes.indices) currentChange(dragging, next)
                    dragging = -1
                    draft = null
                }
            ) { event, shift ->
                val n = notes.getOrNull(dragging)
                if (n != null) {
                    event.consume()
                    delta += shift
                    val ticks = (delta.x * span / (size.width - keys)).roundToInt()
                    val pitch = n.key - (delta.y / row).roundToInt()
                    draft = if (resize) n.copy(duration =
                        snapTick(max(1, n.duration + ticks), grid).coerceIn(1, MAX_TICK - n.tick))
                    else n.copy(tick = snapTick(max(0, n.tick + ticks), grid).coerceAtMost(MAX_TICK - n.duration),
                        key = if (valid(pitch)) pitch else n.key)
                }
            }
        }) {
        val unit = (size.width - keys) / span
        fun x(time: Int) = keys + (time - left) * unit
        fun y(key: Int) = header + (top - key) * row
        fun label(value: String, x: Float, y: Float, color: Color) {
            paint.textSize = 11 * d
            paint.color = color.toArgb()
            paint.isFakeBoldText = true
            drawContext.canvas.nativeCanvas.drawText(value, x, y, paint)
        }
        label("KEY", 9*d, 17*d, Mist)
        val chord = notes.filter { !it.muted && insert in it.tick until it.end }.map { it.key }.toSet()
        for (pitch in low..top) {
            val dark = pitch % 12 in listOf(1, 3, 6, 8, 10)
            val tonic = pitch % 12 == root
            val color = when {
                tonic -> Color(0xff22433e)
                inScale(pitch, root, intervals) -> Color(0xff222c39)
                else -> Color(0xff141820)
            }
            drawRect(if(Panel==Color.White) androidx.compose.ui.graphics.lerp(color,Panel,.91f) else color, Offset(keys, y(pitch)), Size(size.width - keys, row - 1))
            drawRect(if (pitch in chord) Mint else if (dark) Color(0xff10151c) else Color(0xffd7e0ed), Offset(0f, y(pitch)), Size(keys - 2*d, row - 1))
            label(pitchLabel(pitch), 7*d, y(pitch) + row*.68f, if(pitch in chord) Ink else if(dark) Color.White else Color.Black)
        }
        val spacing = if (grid == 1) STEP else grid
        for (time in (left / spacing * spacing)..left + span step spacing) {
            if (time < left) continue
            drawLine(Mist.copy(alpha = if (time % PPQ == 0) .23f else .065f),
                Offset(x(time), header), Offset(x(time), size.height), d)
        }
        for (time in (left / PPQ * PPQ) until left + span step PPQ) {
            if (time >= left) label("${time / (PPQ * beats) + 1}.${time / PPQ % beats + 1}",
                x(time) + 2*d, 17*d, Mist)
        }
        label(listOf("VEL", "BEND", "MOD", "PRES")[lane], 6*d, bottom+25*d, Mint)
        drawLine(Ink, Offset(0f,bottom), Offset(size.width,bottom), 3*d)
        val canvas = drawContext.canvas
        canvas.save()
        canvas.clipRect(keys, 0f, size.width, size.height)
        fun block(n: Note, tint: Color) {
            if (n.key !in low..top || n.end <= left || n.tick >= left + span) return
            val width = max(2*d, n.duration * unit - 2*d)
            val pos = Offset(x(n.tick)+d, y(n.key)+2*d)
            drawRoundRect(tint, pos, Size(width, row-4*d), CornerRadius(4*d))
            if (width > 38*d) label(pitchLabel(n.key), pos.x+5*d, pos.y+14*d, Ink)
        }
        for (n in ghosts) block(n, Color.White.copy(alpha = .14f))
        notes.forEachIndexed { i, original ->
            val n = if (i == dragging) draft ?: original else original
            val tint = when {
                n.muted -> Color.Gray
                i in selected -> Lilac
                else -> Mint
            }
            block(n, tint)
            if (n.tick in left until left + span) {
                val height = max(2*d, n.value(lane) * (size.height-bottom-7*d))
                drawRoundRect(tint, Offset(x(n.tick)+d, size.height - height),
                    Size(min(10*d, max(2*d, unit*STEP*.5f)), height), CornerRadius(3*d))
            }
        }
        val marker = if (open) position else insert.toLong()
        if (marker in left.toLong() until (left + span).toLong())
            drawLine(Color.White, Offset(x(marker.toInt()),0f), Offset(x(marker.toInt()),size.height), 1.5f*d)
        canvas.restore()
    }
}
