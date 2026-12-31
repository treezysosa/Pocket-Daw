package studio.pocket

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

private val mutedText = Color(0xffbac3d4)
private fun letter(i: Int) = ('A' + i).toString()

@Composable
internal fun RackIcon() {
    val ink = LocalContentColor.current
    Canvas(Modifier.size(24.dp)) {
        val u = size.width / 8
        for (x in 0..2) for (y in 0..2)
            drawRoundRect(ink, Offset(3*x*u, 3*y*u), Size(2*u, 2*u), CornerRadius(u/2))
    }
}

@Composable
private fun RackSlider(title: String, value: Int, range: IntRange, suffix: String = "", change: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), color = mutedText)
        Text("$value$suffix", color = Mint, fontWeight = FontWeight.Bold)
    }
    Slider(value.toFloat(), { change(it.roundToInt()) },
        modifier = Modifier.semantics { contentDescription = title },
        valueRange = range.first.toFloat()..range.last.toFloat())
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ChannelRack(library: Library, beat: Double, open: Boolean, playlist: () -> Unit) {
    val song = library.current.arrangement
    val rack = song.rack
    var editing by rememberSaveable { mutableIntStateOf(0) }
    var lane by rememberSaveable { mutableIntStateOf(0) }
    var step by rememberSaveable { mutableIntStateOf(0) }
    var offset by rememberSaveable { mutableIntStateOf(0) }
    var dialog by rememberSaveable { mutableStateOf("") }
    val id = editing.coerceIn(rack.patterns.indices)
    val pattern = rack.patterns[id]
    val voice = Voice.entries[lane]
    val channel = rack.channels[lane]
    val now = if (open) rack.at((beat * 4).toLong()) else null
    val preview = remember { Audition() }
    DisposableEffect(open) { onDispose { preview.close() } }
    val close = { dialog = "" }
    fun set(next: Rack) = library.arrange(song.copy(rack = next))
    fun change(p: Pattern) = set(rack.pattern(id, p))
    fun choose(i: Int) {
        editing = i
        offset = 0
        step = 0
    }
    fun hear(i: Int, hit: Strike) {
        if (!open) runCatching {
            preview.play(Note(0, STEP, Voice.entries[i].key + hit.pitch, hit.velocity, voice = i+1))
        }.onFailure { library.message = "Preview unavailable." }
    }
    fun create(p: Pattern) {
        val next = rack.patterns.size
        set(rack.copy(patterns = rack.patterns + p, chain = rack.chain + next))
        choose(next)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Channel rack", Modifier.weight(1f), fontSize = 22.sp, fontWeight = FontWeight.Bold)
        TextButton({ library.history(true) }, enabled = library.canUndo) { Text("Undo") }
        TextButton({ library.history(false) }, enabled = library.canRedo) { Text("Redo") }
    }
    Tools {
        fun startBeat(style: Session) {
            val result = rack.addStarter(id, style)
            if (result == null) {
                library.message = "No room for another beat. Free a pattern and a chain slot."
                return
            }
            set(result.first)
            choose(result.second)
            close()
        }
        Tool("Quick beat", !open) { startBeat(Session.HIP) }
        Tool("Styles", !open) { dialog = "Styles" }
        if (dialog == "Styles") Editor("Beat starters", close) {
            Text("Use the current tempo. A new pattern follows your chain if this one is in use.")
            beatStarters.forEach { style ->
                Tool(style.label, !open) { startBeat(style) }
            }
        }
        Button({ dialog = "Patterns" }, contentPadding = PaddingValues(horizontal = 12.dp)) {
            Text("Pattern ${letter(id)}")
        }
        Tool("${pattern.size} steps") { dialog = "Length" }
        Tool("Chain · ${rack.chain.size}") { dialog = "Chain" }
        Tool("Swing ${pattern.swing}%") { dialog = "Swing" }
        Tool("Variation",rack.patterns.size<16 && rack.chain.size<32) { create(pattern.variation()) }
        Tool("Hat roll",step<pattern.size) { dialog="Hat roll" }
        Tool("To piano roll", !open) { dialog = "Convert" }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(when {
            rack.bypass -> "RACK OFF"
            now != null -> "PLAYING  ${letter(now.first)}  ·  ${now.second+1}"
            id !in rack.chain -> "NOT IN CHAIN"
            else -> rack.chain.joinToString("  →  ") { letter(it) }
        }, Modifier.weight(1f), maxLines = 1, color = if (rack.bypass) mutedText else Mint,
            fontWeight = FontWeight.Bold, fontSize = 13.sp)
        FilterChip(rack.loop, { set(rack.copy(loop = !rack.loop)) }, { Text("Loop") })
        Spacer(Modifier.width(8.dp))
        FilterChip(!rack.bypass, { set(rack.copy(bypass = !rack.bypass)) }, { Text("Rack on") })
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val page = when {
            maxWidth >= 720.dp -> 16
            maxWidth >= 360.dp -> 8
            else -> 4
        }
        val first = (offset.coerceAtMost(pattern.size - 1) / page) * page
        val current = if (now?.first == id) now.second else -1
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("CHANNEL", Modifier.width(84.dp), fontSize = 11.sp, color = mutedText)
                repeat(page) { j ->
                    val s = first + j
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        Text(if (s < pattern.size) "${s+1}" else "", color = if (s == current) Mint else mutedText,
                            fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Voice.entries.forEachIndexed { i, v ->
                val color = colors[i]
                val ch = rack.channels[i]
                Row(Modifier.height(46.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.width(84.dp).fillMaxHeight().padding(end = 4.dp)
                        .background(color.copy(alpha = if (i == lane) .22f else .085f), RoundedCornerShape(9.dp))
                        .clickable { lane = i; dialog = "Channel" }.padding(start = 7.dp),
                        verticalArrangement = Arrangement.Center) {
                        Text(v.label, color = color, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1)
                        Text(when {
                            ch.mute -> "MUTE"
                            ch.solo -> "SOLO"
                            else -> "BUS ${ch.bus+1}"
                        }, color = mutedText, fontSize = 10.sp, lineHeight = 12.sp)
                    }
                    repeat(page) { j ->
                        val s = first + j
                        val hit = pattern.lanes[i][s]
                        val enabled = s < pattern.size
                        val shape = RoundedCornerShape(7.dp)
                        val base = when {
                            !enabled -> Color(0xff151820)
                            hit != null -> color.copy(alpha = .4f + hit.velocity * .6f/127)
                            Panel==Color.White -> Color(0xffe1e6ee)
                            s / 4 % 2 == 0 -> Color(0xff2b3240)
                            else -> Color(0xff383f50)
                        }
                        val border = when {
                            current == s -> Color.White
                            lane == i && step == s && enabled -> color
                            else -> Color.Transparent
                        }
                        Box(Modifier.weight(1f).fillMaxHeight().padding(2.dp)
                            .background(base, shape).border(2.dp, border, shape)
                            .semantics {
                                contentDescription = "${v.label} step ${s+1}"
                                stateDescription = if (hit != null && enabled) "On" else "Off"
                            }
                            .combinedClickable(enabled = enabled,
                                onLongClick = { lane = i; step = s; dialog = "Step" },
                                onClick = {
                                    lane = i
                                    step = s
                                    val value = if (hit == null) Strike() else null
                                    change(pattern.put(i, s, value))
                                    if (value != null) hear(i, value)
                                }),
                            contentAlignment = Alignment.Center) {
                            if (hit != null && enabled) {
                                if (hit.repeats > 1) Text("×${hit.repeats}", color = Ink, fontWeight = FontWeight.Bold)
                                else Box(Modifier.size(7.dp).background(Ink.copy(alpha = .56f), shape))
                                if (hit.chance < 100) Box(Modifier.align(Alignment.BottomCenter)
                                    .padding(bottom = 4.dp).height(3.dp).fillMaxWidth(.65f).background(Ink))
                            }
                        }
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton({ offset = first-page }, enabled = first > 0) { Text("‹ Prev") }
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text("${first+1} – ${minOf(first+page,pattern.size)}  /  ${pattern.size}", color = mutedText)
                }
                TextButton({ offset = first+page }, enabled = first+page < pattern.size) { Text("Next ›") }
            }
        }
    }
    Tools {
        Tool("Step ${step+1}", step < pattern.size) { dialog = "Step" }
        Tool("Fill") { dialog = "Fill" }
        Tool(voice.label + " settings") { dialog = "Channel" }
        Tool("To piano roll", !open) { dialog = "Convert" }
    }
    Text("Variation appends a fill. Hold a step to edit the hit. Tap a channel name for routing, mute and solo.",
        color = mutedText, fontSize = 13.sp)
    when (dialog) {
        "Step" -> HitEditor(voice, step, pattern.lanes[lane][step] ?: Strike(), close) {
            change(pattern.put(lane, step, it))
            hear(lane, it)
            close()
        }
        "Channel" -> Editor(voice.label, close, "Close") {
            ChannelControls(channel, true) { set(rack.channel(lane, it)) }
            Button({ close(); dialog = "Fill" }) { Text("Quick fill") }
        }
        "Length" -> Editor("Pattern length", close) {
            var custom by rememberSaveable { mutableStateOf(pattern.size.toString()) }
            Row {
                listOf(16,32,64,128).forEach { n ->
                    TextButton({ change(pattern.copy(size = n)); offset = 0; step = 0; close() },
                        Modifier.weight(1f)) { Text("$n") }
                }
            }
            OutlinedTextField(custom, { custom = it.filter(Char::isDigit).take(3) },
                label = { Text("Custom steps · 1–128") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            Button({ change(pattern.copy(size = custom.toInt())); step = 0; offset = 0; close() },
                enabled = (custom.toIntOrNull() ?: 0) in 1..128) { Text("Set length") }
        }
        "Hat roll" -> Editor("Hat roll",close) {
            Text("Starts on step ${step+1}. Stops at the pattern end.")
            var length by remember { mutableIntStateOf(1) }
            Tools {
                listOf(1,2,4,8).forEach { n ->
                    Tool(if(length==n) "✓ $n" else "$n",n<=pattern.size-step) { length=n }
                }
            }
            Text("Hits per step · ${length} steps")
            Tools {
                listOf(1,2,3,4,8).forEach { rate ->
                    Tool("×$rate") {
                        change(pattern.hatRoll(step,rate,length))
                        lane=Voice.HAT.ordinal
                        close()
                    }
                }
            }
        }
        "Swing" -> Editor("Pattern swing", close) {
            var swing by remember { mutableIntStateOf(pattern.swing) }
            Tools {
                listOf(0,15,30,50).forEach { value ->
                    Tool(if(swing==value) "✓ $value%" else "$value%") { swing=value }
                }
            }
            Text("Delays alternate sixteenths by ${STEP*swing/100} ticks.")
            RackSlider("Offbeat delay", swing, 0..50, "%") { swing = it }
            Button({ change(pattern.copy(swing = swing)); close() }) { Text("Apply") }
        }
        "Fill" -> Editor("Fill ${voice.label}", close) {
            Text("Replace the active steps on this channel.")
            listOf("Every step" to 1, "Every other step" to 2, "Every beat" to 4,
                "Backbeat" to 8, "Clear lane" to 0).forEach { (name, every) ->
                OutlinedButton({ change(pattern.fill(lane, every, if (every == 8) 4 else 0)); close() },
                    Modifier.fillMaxWidth()) { Text(name) }
            }
            Button({ change(pattern.fill(lane, 1, repeats = 2)); close() }) { Text("Double roll") }
        }
        "Patterns" -> Editor("Patterns", close) {
            rack.patterns.chunked(4).forEachIndexed { part, values ->
                Row { values.indices.forEach { i ->
                    val n = part * 4 + i
                    TextButton({ choose(n); close() }) { Text(letter(n)) }
                } }
            }
            val room = rack.patterns.size < 16 && rack.chain.size < 32
            Text("New patterns are appended to the chain.")
            Button({ create(pattern); close() }, enabled = room) { Text("Duplicate pattern") }
            OutlinedButton({ create(Pattern(size = pattern.size)); close() }, enabled = room) { Text("New pattern") }
            if (rack.patterns.size > 1) {
                var confirm by remember { mutableStateOf(false) }
                TextButton({
                    if (!confirm) confirm = true
                    else {
                        val chain = rack.chain.filter { it != id }.map { if (it > id) it-1 else it }
                        set(rack.copy(patterns = rack.patterns.toMutableList().apply { removeAt(id) },
                            chain = chain.ifEmpty { listOf(0) }))
                        choose(0)
                        close()
                    }
                }) { Text(if (confirm) "Confirm removal" else "Delete pattern") }
            }
        }
        "Chain" -> Editor("Pattern chain", close, "Close") {
            Text("Tap a pattern below to append it. Tap a chain entry to remove it.")
            Text("Chain  ·  ${rack.length} steps", color = Mint)
            Tools {
                rack.chain.forEachIndexed { i, n ->
                    Tool("${i+1} · ${letter(n)}", rack.chain.size > 1) {
                        set(rack.copy(chain = rack.chain.toMutableList().apply { removeAt(i) }))
                    }
                }
            }
            Label("APPEND")
            Tools {
                rack.patterns.indices.forEach { n ->
                    Tool("+ ${letter(n)}", rack.chain.size < 32) { set(rack.copy(chain = rack.chain + n)) }
                }
            }
            OutlinedButton({ set(rack.copy(chain = listOf(id))) }) { Text("Use only ${letter(id)}") }
            Button(close) { Text("Done") }
        }
        "Convert" -> Editor("Send to piano roll", close) {
            Text("Copy one pass of the audible chain to new playlist tracks at bar 1. The original rack will be switched off.")
            Button({
                close()
                runCatching {
                    val tracks = rack.tracks()
                    require(tracks.isNotEmpty()) { "No audible hits in the first pass." }
                    require(song.tracks.size + tracks.size <= 64 &&
                        song.tracks.sumOf { it.clips.size } + tracks.sumOf { it.clips.size } <= 2048) { "Playlist is full." }
                    library.arrange(song.copy(tracks = tracks + song.tracks, rack = rack.copy(bypass = true)))
                    playlist()
                }.onFailure { library.message = it.message ?: "Shorten the chain and retry." }
            }) { Text("Create clips") }
        }
    }
}

@Composable
private fun HitEditor(voice: Voice, step: Int, initial: Strike, close: () -> Unit, apply: (Strike) -> Unit) {
    var hit by remember { mutableStateOf(initial) }
    Editor("${voice.label}  ·  Step ${step+1}", close) {
        Tools {
            listOf(1,2,3,4,6,8).forEach { n ->
                Tool("×$n") { hit = hit.copy(repeats = n) }
            }
        }
        RackSlider("Repeats", hit.repeats, 1..8) { hit = hit.copy(repeats = it) }
        RackSlider("Velocity", hit.velocity, 1..127) { hit = hit.copy(velocity = it) }
        RackSlider("Probability", hit.chance, 0..100, "%") { hit = hit.copy(chance = it) }
        RackSlider("Pitch", hit.pitch, -24..24, " st") { hit = hit.copy(pitch = it) }
        RackSlider("Pan", hit.pan, -100..100) { hit = hit.copy(pan = it) }
        RackSlider("Timing", hit.shift, -120..120, " ticks") { hit = hit.copy(shift = it) }
        Row {
            Button({ apply(hit) }) { Text("Apply hit") }
            TextButton({ hit = Strike() }) { Text("Reset") }
        }
    }
}

@Composable
private fun ChannelControls(c: Channel, route: Boolean, change: (Channel) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(c.mute, { change(c.copy(mute = !c.mute)) }, { Text("Mute") })
        FilterChip(c.solo, { change(c.copy(solo = !c.solo)) }, { Text("Solo") })
    }
    if (route) {
        Label("MIXER BUS")
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(4) { n ->
                FilterChip(c.bus == n, { change(c.copy(bus = n)) }, { Text("${n+1}") })
            }
        }
    }
    RackSlider("Level", c.gain, 0..125, "%") { change(c.copy(gain = it)) }
    RackSlider("Pan", c.pan, -100..100) { change(c.copy(pan = it)) }
    TextButton({ change(Channel(bus = c.bus, gain = if (route) 90 else 100)) }) { Text("Reset controls") }
}

@Composable
internal fun RackMixer(library: Library) {
    var index by rememberSaveable { mutableIntStateOf(0) }
    val song = library.current.arrangement
    val rack = song.rack
    Block {
        Label("RACK BUSES")
        Tools {
            rack.buses.indices.forEach { i ->
                FilterChip(index == i, { index = i }, { Text("Bus ${i+1}") })
            }
        }
        val inputs = Voice.entries.filter { rack.channels[it.ordinal].bus == index }
        Text(inputs.joinToString("  ·  ") { it.label }.ifEmpty { "No channels assigned" }, color = Mint)
        ChannelControls(rack.buses[index], false) { library.arrange(song.copy(rack = rack.bus(index, it))) }
    }
}
