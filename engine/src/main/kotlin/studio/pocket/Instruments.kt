package studio.pocket

import studio.pocket.Param.*
import java.io.DataInputStream
import java.io.DataOutputStream

// Ordinals are part of the version 5 project and JNI formats. Append, never reorder.
enum class Instrument(val title: String, val description: String) {
    FLUX("Flux Mini", "Subtractive synth"),
    ATLAS("Atlas", "Multisample keyboard"),
    MERIDIAN("Meridian", "GM program bank"),
    CITRON("Citron", "Monophonic acid bass"),
    HALO("Halo", "Stereo saw ensemble"),
    MOSAIC("Mosaic", "Sample slicer"),
    PRISM("Prism", "Three oscillators"),
    VOLT("Volt", "Drum machine"),
    LUMEN("Lumen","Phase modulation")
}

enum class Param(val label: String, val initial: Int, val range: IntRange = 0..100) {
    ATTACK("Attack · ms", 4, 0..2000), DECAY("Decay · ms", 250, 5..3000),
    SUSTAIN("Sustain", 65), RELEASE("Release · ms", 120, 5..3000),
    CUTOFF("Cutoff", 78), RESONANCE("Resonance", 10), FILTER("Filter", 0, 0..2),
    RATE("LFO · tenths of Hz", 45, 1..150), DEPTH("Vibrato", 0),
    GLIDE("Glide · ms", 0, 0..800), VOICES("Unison", 1, 1..7),
    DETUNE("Detune · cents", 14, 0..50), SPREAD("Stereo width", 70),
    BLEND("Blend", 55), DRIVE("Drive", 20), ENV("Filter envelope", 65),
    ACCENT("Accent", 50), PROGRAM("Program", 0, 0..127), BANK("Bank", 0, 0..3),
    WAVE1("Wave 1", 2, 0..4), LEVEL1("Level 1", 90), TUNE1("Semitones 1", 0, -24..24),
    FINE1("Cents 1", 0, -50..50), PAN1("Pan 1", 0, -100..100), PHASE1("Phase 1", 0, 0..359),
    WAVE2("Wave 2", 1, 0..4), LEVEL2("Level 2", 50), TUNE2("Semitones 2", -12, -24..24),
    FINE2("Cents 2", 4, -50..50), PAN2("Pan 2", -35, -100..100), PHASE2("Phase 2", 0, 0..359),
    WAVE3("Wave 3", 0, 0..4), LEVEL3("Level 3", 45), TUNE3("Semitones 3", 12, -24..24),
    FINE3("Cents 3", -5, -50..50), PAN3("Pan 3", 35, -100..100), PHASE3("Phase 3", 0, 0..359),
    SYNC("Hard sync", 0, 0..1), ARP("Arpeggiator", 0, 0..3),
    ROTATE("Round robin", 0, 0..1), CHANNEL("MIDI channel · 0 all", 0, 0..16),
    POLY("Polyphony", 16, 1..32)
}

data class Zone(
    val sample: String = "", val root: Int = 60, val low: Int = 0, val high: Int = 127,
    val minVelocity: Int = 1, val maxVelocity: Int = 127, val start: Int = 0, val end: Int = 10000,
    val tune: Int = 0, val level: Int = 100, val pan: Int = 0, val loop: Boolean = false,
    val reverse: Boolean = false, val normalize: Boolean = false, val choke: Int = 0
) {
    init {
        require(sample.isEmpty() || sample.matches(Regex("[0-9a-f]{64}")))
        require(root in 0..127 && low in 0..high && high <= 127)
        require(minVelocity in 1..maxVelocity && maxVelocity <= 127)
        require(start in 0 until end && end <= 10000 && tune in -36..36)
        require(level in 0..150 && pan in -100..100 && choke in 0..16)
    }
    fun matches(n: Note) = n.key in low..high && n.velocity in minVelocity..maxVelocity
    fun write(out: DataOutputStream) = with(out) {
        writeUTF(sample)
        listOf(root, low, high, minVelocity, maxVelocity, start, end, tune, level, pan, choke)
            .forEach { writeShort(it) }
        writeBoolean(loop)
        writeBoolean(reverse)
        writeBoolean(normalize)
    }
    companion object {
        fun read(input: DataInputStream): Zone = with(input) {
            fun number() = readShort().toInt()
            Zone(readUTF(), number(), number(), number(), number(), number(), number(), number(),
                number(), number(), number(), choke = number(), loop = readBoolean(),
                reverse = readBoolean(), normalize = readBoolean())
        }
    }
}

fun slices(sample: String, cuts: List<Int>): List<Zone> {
    require(cuts.size in 2..65 && cuts.first() == 0 && cuts.last() == 10000)
    return cuts.zipWithNext().mapIndexed { i, (a, b) ->
        Zone(sample, 36+i, 36+i, 36+i, start = a, end = b)
    }
}

fun divisions(count: Int) = (0..count).map { it * 10000 / count }

data class Patch(
    val kind: Instrument,
    val params: Map<Param, Int> = emptyMap(),
    val zones: List<Zone> = emptyList()
) {
    init {
        require(params.all { (key, value) -> value in key.range } && zones.size <= 128)
        require(kind!=Instrument.LUMEN || zones.isEmpty())
        require(kind !in listOf(Instrument.ATLAS, Instrument.MOSAIC, Instrument.VOLT) || zones.isNotEmpty())
    }
    operator fun get(k: Param) = params[k] ?: k.initial
    fun set(k: Param, value: Int) = copy(params = params + (k to value))
    fun uses(hash: String) = zones.any { it.sample == hash }
    fun layers(note: Note, occurrence: Int): List<Zone> {
        if (zones.isEmpty()) return listOf(Zone())
        val matches = zones.filter { it.matches(note) }
        return if (this[Param.ROTATE] == 1 && matches.size > 1)
            listOf(matches[occurrence % matches.size]) else matches
    }
    fun write(out: DataOutputStream) = with(out) {
        writeByte(kind.ordinal)
        writeByte(params.size)
        for ((k,v) in params) { writeByte(k.ordinal); writeShort(v) }
        writeByte(zones.size)
        zones.forEach { it.write(out) }
    }
    companion object {
        fun read(input: DataInputStream): Patch = with(input) {
            val kind = Instrument.entries[readUnsignedByte()]
            val params = buildMap {
                repeat(readUnsignedByte().also { require(it <= Param.entries.size) }) {
                    val k = Param.entries[readUnsignedByte()]
                    require(put(k, readShort().toInt()) == null)
                }
            }
            Patch(kind, params, List(readUnsignedByte().also { require(it <= 128) }) { Zone.read(input) })
        }
    }
}

fun factory(kind: Instrument): Map<String, Patch> = run {
    val zones = when (kind) {
        Instrument.ATLAS -> listOf(Zone())
        Instrument.MOSAIC -> slices("", divisions(8))
        Instrument.VOLT -> List(16) { i ->
            Zone("", 36+i, 36+i, 36+i, choke = if (i in listOf(2,3)) 1 else 0)
        }
        else -> emptyList()
    }
    fun make(vararg options: Pair<Param, Int>) = Patch(kind, mapOf(*options), zones)
    when (kind) {
        Instrument.FLUX -> linkedMapOf("Copper lead" to make(VOICES to 3, DETUNE to 9),
            "Soft bass" to make(WAVE1 to 3, CUTOFF to 42, WAVE2 to 0),
            "Low tide" to make(ATTACK to 420, RELEASE to 980, DEPTH to 18, VOICES to 5))
        Instrument.ATLAS -> linkedMapOf("Glass string" to make(SUSTAIN to 100),
            "Distant pluck" to make(ATTACK to 80, CUTOFF to 45, RELEASE to 740))
        Instrument.MERIDIAN -> linkedMapOf("Grand" to make(PROGRAM to 0), "Vibes" to make(PROGRAM to 11),
            "Strings" to make(PROGRAM to 48, ATTACK to 150), "Warm pad" to make(PROGRAM to 89, RELEASE to 900))
        Instrument.CITRON -> linkedMapOf("Tart" to make(CUTOFF to 27, RESONANCE to 70, DRIVE to 62, GLIDE to 45),
            "Rubber" to make(WAVE1 to 3, CUTOFF to 32, RESONANCE to 45, DRIVE to 34, DECAY to 570))
        Instrument.HALO -> linkedMapOf("Wide light" to make(VOICES to 7, BLEND to 90, DETUNE to 21),
            "Daybreak" to make(VOICES to 5, DETUNE to 12, ATTACK to 370, RELEASE to 900, CUTOFF to 55))
        Instrument.MOSAIC -> linkedMapOf("Eight cuts" to make(ATTACK to 0, SUSTAIN to 100),
            "Sixteen cuts" to make(ATTACK to 0).copy(zones = slices("", divisions(16))))
        Instrument.PRISM -> linkedMapOf("Three lights" to make(), "Edge sync" to make(
            SYNC to 1, TUNE2 to 7, WAVE2 to 2, WAVE3 to 3, TUNE3 to 19, RESONANCE to 35))
        Instrument.LUMEN -> linkedMapOf("Pulse glass" to make(BLEND to 72, DRIVE to 36, RELEASE to 560),
            "Hollow reed" to make(BLEND to 30, DRIVE to 4, ATTACK to 45))
        Instrument.VOLT -> linkedMapOf("Circuit" to make(ATTACK to 0, SUSTAIN to 100, CUTOFF to 100),
            "Dust" to make(ATTACK to 0, DECAY to 90, SUSTAIN to 24, CUTOFF to 67))
    }
}

internal data class Hit(val tick: Long, val note: Note, val clip: Clip, val zone: Zone,
                        val previous: Int, var limit: Int = 0) {
    fun packet(track: Track, patch: Patch, source: Int): IntArray = with(zone) {
        fun Boolean.bit() = if (this) 1 else 0
        Param.entries.map { when {
            it == PROGRAM && note.program >= 0 -> note.program
            it == BANK && note.bank in 0..3 -> note.bank
            else -> patch[it]
        } }.toIntArray() + intArrayOf(
            patch.kind.ordinal, note.duration, note.key, note.velocity, note.bend,
            note.pressure, note.modulation, (track.pan + note.pan + pan).coerceIn(-100,100),
            track.gain * clip.gain * level / 100, previous, note.channel, source,
            root, start, end, tune, loop.bit(), reverse.bit(), normalize.bit(), clip.fade.bit(), limit)
    }
}

internal fun instrumentHits(track: Track, patch: Patch): List<Hit> {
    val channel = patch[CHANNEL]
    val notes = mutableListOf<Pair<Clip, Note>>()
    for (clip in track.clips) {
        if (clip.muted || clip.source.isNotEmpty()) continue
        val groups = clip.rollNotes().filter { !it.muted && (channel == 0 || it.channel+1 == channel) }
            .groupBy { it.tick }
        for ((at, group) in groups) {
            if (patch[ARP] == 0 || group.size == 1) {
                group.forEach { notes.add(clip to it) }
            } else {
                val interval = PPQ shr patch[ARP]
                val chord = group.sortedBy { it.key }
                val end = chord.maxOf { it.end }
                for ((i,tick) in (at until end step interval).withIndex()) {
                    notes.add(clip to chord[i % chord.size].copy(tick = tick, duration = minOf(interval,end-tick)))
                    require(notes.size <= 65536) { "Shorten the arpeggio" }
                }
            }
            require(notes.size <= 65536) { "Too many notes" }
        }
    }
    val hits = mutableListOf<Hit>()
    val counters = IntArray(128)
    val active = ArrayDeque<Hit>()
    val capacity = if (patch.kind == Instrument.CITRON) 1 else patch[POLY]
    var last: Int? = null
    for ((clip,n) in notes.sortedBy { it.first.start.toLong()*STEP + it.second.tick }) {
        val tick = clip.start.toLong()*STEP + n.tick
        fun stop(old: Hit) {
            if (old.tick == tick) hits.remove(old)
            else old.limit = (tick-old.tick).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        }
        for (z in patch.layers(n,counters[n.key]++)) {
            if (z.choke != 0) active.removeAll {
                val choke = it.zone.choke == z.choke && it.tick < tick
                if (choke) stop(it)
                choke
            }
            if (active.size == capacity) stop(active.removeFirst())
            val hit = Hit(tick,n,clip,z,last ?: n.key)
            hits.add(hit)
            active.addLast(hit)
            require(hits.size <= 65536) { "Too many sample layers" }
        }
        last = n.key
    }
    return hits
}
