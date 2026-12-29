package studio.pocket

import java.io.DataInputStream
import java.io.DataOutputStream

// Step offsets, swing and ratchets are compiled into the same 960 PPQ clock as the roll.
enum class Voice(val label: String, val key: Int) {
    KICK("Kick", 36), SNARE("Snare", 38), HAT("Hat", 42), OPEN("Open hat", 46),
    CLAP("Clap", 39), TOM("Tom", 45), BASS("Bass", 36), KEYS("Keys", 60)
}

data class Strike(
    val velocity: Int = 100, val chance: Int = 100, val pitch: Int = 0,
    val pan: Int = 0, val shift: Int = 0, val repeats: Int = 1
) {
    init {
        require(velocity in 1..127 && chance in 0..100 && pitch in -24..24)
        require(pan in -100..100 && shift in -120..120 && repeats in 1..8)
    }
}

data class Channel(
    val mute: Boolean = false, val solo: Boolean = false,
    val gain: Int = 90, val pan: Int = 0, val bus: Int = 0
) {
    init { require(gain in 0..125 && pan in -100..100 && bus in 0..3) }
}

data class Pattern(
    val size: Int = 16, val swing: Int = 0,
    val lanes: List<Map<Int, Strike>> = List(Voice.entries.size) { emptyMap() }
) {
    init {
        require(size in 1..128 && swing in 0..50 && lanes.size == Voice.entries.size)
        // Shortening a pattern hides its tail until the user extends it again.
        require(lanes.all { lane -> lane.keys.all { it in 0..127 } })
    }

    fun lane(index: Int, hits: Map<Int, Strike>) =
        copy(lanes = lanes.toMutableList().apply { set(index, hits) })

    fun put(index: Int, step: Int, strike: Strike?): Pattern {
        val hits = lanes[index]
        return lane(index, if (strike == null) hits - step else hits + (step to strike))
    }

    fun fill(index: Int, every: Int, first: Int = 0, repeats: Int = 1): Pattern {
        val tail = lanes[index].filterKeys { it >= size }
        val hits = if (every == 0) emptyMap() else
            (first until size step every).associateWith { Strike(repeats = repeats) }
        return lane(index, tail + hits)
    }
}

data class Trigger(val note: Note, val chance: Int, val group: Int)

data class Rack(
    val patterns: List<Pattern> = listOf(Pattern()),
    val chain: List<Int> = listOf(0),
    val channels: List<Channel> = Voice.entries.map { Channel(bus = it.ordinal / 2) },
    val buses: List<Channel> = List(4) { Channel(gain = 100) },
    val loop: Boolean = true, val bypass: Boolean = false
) {
    init {
        require(patterns.size in 1..16 && chain.size in 1..32 && chain.all { it in patterns.indices })
        require(channels.size == Voice.entries.size && buses.size == 4)
    }

    val length get() = chain.sumOf { patterns[it].size }
    fun pattern(i: Int, value: Pattern) = copy(patterns = patterns.toMutableList().apply { set(i, value) })
    fun channel(i: Int, value: Channel) = copy(channels = channels.toMutableList().apply { set(i, value) })
    fun bus(i: Int, value: Channel) = copy(buses = buses.toMutableList().apply { set(i, value) })

    fun at(step: Long): Pair<Int, Int>? {
        if (bypass || (!loop && step >= length)) return null
        var local = (step % length).toInt()
        for (id in chain) {
            if (local < patterns[id].size) return id to local
            local -= patterns[id].size
        }
        return null
    }

    fun triggers(): List<Trigger> = buildList {
        val solo = channels.any { it.solo }
        val soloBus = buses.any { it.solo }
        var base = 0
        for (id in chain) {
            val pattern = patterns[id]
            for ((lane, channel) in channels.withIndex()) {
                val bus = buses[channel.bus]
                if (channel.mute || bus.mute || solo && !channel.solo || soloBus && !bus.solo) continue
                val voice = Voice.entries[lane]
                for ((step, hit) in pattern.lanes[lane]) {
                    if (step >= pattern.size || hit.chance == 0) continue
                    val velocity = (hit.velocity * channel.gain * bus.gain + 5000) / 10000
                    if (velocity == 0) continue
                    val delay = if (step % 2 == 1) STEP * pattern.swing / 100 else 0
                    val start = (step * STEP + delay + hit.shift).coerceIn(0, pattern.size * STEP - 1)
                    val window = minOf(STEP, pattern.size * STEP - start)
                    val voiceLength = if (hit.repeats > 1) window / hit.repeats else when (voice) {
                        Voice.KICK, Voice.OPEN, Voice.TOM -> 480
                        Voice.HAT -> 120
                        else -> STEP
                    }
                    for (repeat in 0 until hit.repeats) {
                        val tick = start + repeat * window / hit.repeats
                        val duration = minOf(voiceLength, pattern.size * STEP - tick)
                        if (duration < 1) continue
                        val n = Note(base * STEP + tick, duration, voice.key + hit.pitch,
                            velocity.coerceAtMost(127), if (lane < 6) 9 else lane,
                            voice = lane + 1, pan = (channel.pan + bus.pan + hit.pan).coerceIn(-100, 100))
                        add(Trigger(n, hit.chance, (base + step) * 8 + lane))
                    }
                }
            }
            base += pattern.size
        }
    }

    fun publish() {
        val events = if (bypass) emptyList() else triggers()
        val data = IntArray(events.size * 8)
        var i = 0
        for ((note, chance, group) in events) {
            data[i++] = note.tick
            data[i++] = note.duration
            data[i++] = note.voice
            data[i++] = note.key
            data[i++] = note.velocity
            data[i++] = note.pan
            data[i++] = chance
            data[i++] = group
        }
        NativeEngine.rack(data, length * STEP, loop)
    }

    // The same deterministic probability draw as the first pass of the native player.
    fun tracks(): List<Track> = triggers().filter {
        chanceRoll(it.group, 0) < it.chance
    }.groupBy { it.note.voice }.toSortedMap().map { (voice, hits) ->
        val notes = hits.map { it.note }.sortedBy { it.tick }
        Track(Voice.entries[voice - 1].label, voice - 1,
            listOf(Clip(0, length, steps = 0, gain = 100, notes = notes)), gain = 100)
    }

    internal fun write(out: DataOutputStream) = with(out) {
        writeBoolean(loop)
        writeBoolean(bypass)
        for (c in channels + buses) {
            writeBoolean(c.mute)
            writeBoolean(c.solo)
            writeByte(c.gain)
            writeByte(c.pan)
            writeByte(c.bus)
        }
        writeByte(patterns.size)
        for (p in patterns) {
            writeByte(p.size)
            writeByte(p.swing)
            for (lane in p.lanes) {
                writeByte(lane.size)
                for ((step, h) in lane) {
                    writeByte(step)
                    writeByte(h.velocity)
                    writeByte(h.chance)
                    writeByte(h.pitch)
                    writeByte(h.pan)
                    writeByte(h.shift)
                    writeByte(h.repeats)
                }
            }
        }
        writeByte(chain.size)
        chain.forEach { writeByte(it) }
    }

    companion object {
        internal fun read(input: DataInputStream): Rack = with(input) {
            fun signed() = readByte().toInt()
            val loop = readBoolean()
            val bypass = readBoolean()
            fun channel() = Channel(readBoolean(), readBoolean(), readUnsignedByte(), signed(), signed())
            val channels = List(8) { channel() }
            val buses = List(4) { channel() }
            val patterns = List(readUnsignedByte().also { require(it in 1..16) }) {
                Pattern(readUnsignedByte(), readUnsignedByte(), List(8) {
                    buildMap {
                        repeat(readUnsignedByte().also { require(it <= 128) }) {
                            val step = readUnsignedByte()
                            require(put(step, Strike(readUnsignedByte(), readUnsignedByte(),
                                signed(), signed(), signed(), readUnsignedByte())) == null)
                        }
                    }
                })
            }
            Rack(patterns, List(readUnsignedByte()) { readUnsignedByte() }, channels, buses, loop, bypass)
        }
    }
}

fun chanceRoll(group: Int, cycle: Int): Int {
    var x = (group + 1) * 0x45d9f3b + cycle * 0x9e3779b9.toInt()
    x = (x xor (x ushr 16)) * 0x45d9f3b
    return ((x xor (x ushr 16)) ushr 1) % 100
}
