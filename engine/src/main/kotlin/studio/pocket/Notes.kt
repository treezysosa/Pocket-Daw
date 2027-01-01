package studio.pocket

import java.io.DataInputStream
import java.io.DataOutputStream
import kotlin.math.*

const val PPQ = 960
const val STEP = PPQ / 4
const val MAX_TICK = 0x0fffffff
const val NOTE_LIMIT = 32768

data class Note @JvmOverloads constructor(
    val tick: Int, val duration: Int, val key: Int, val velocity: Int = 96,
    val channel: Int = 0, val bend: Int = 0, val modulation: Int = 0,
    val pressure: Int = 0, val muted: Boolean = false,
    val voice: Int = 0, val pan: Int = 0, val program: Int = -1, val bank: Int = -1
) {
    val end get() = tick + duration
    init {
        require(tick in 0 until MAX_TICK && duration in 1..MAX_TICK - tick)
        require(program in -1..127 && bank in -1..127)
        require(voice in 0..8 && pan in -100..100)
        require(key in 0..127 && velocity in 1..127 && channel in 0..15)
        require(bend in -8192..8191 && modulation in 0..127 && pressure in 0..127)
    }

    internal fun write(out: DataOutputStream) = with(out) {
        writeInt(tick)
        writeInt(duration)
        writeByte(key)
        writeByte(velocity)
        writeByte(channel)
        writeShort(bend)
        writeByte(modulation)
        writeByte(pressure)
        writeBoolean(muted)
        writeByte(voice)
        writeByte(pan)
        writeByte(program)
        writeByte(bank)
    }

    fun quantize(grid: Int) = copy(tick = snapTick(tick, grid).coerceAtMost(MAX_TICK - duration))

    companion object {
        internal fun read(input: DataInputStream, version: Int) = with(input) {
            Note(readInt(), readInt(), readUnsignedByte(), readUnsignedByte(), readUnsignedByte(),
                readShort().toInt(), readUnsignedByte(), readUnsignedByte(), readBoolean(),
                if (version >= 4) readUnsignedByte() else 0, if (version >= 4) readByte().toInt() else 0,
                if (version >= 5) readByte().toInt() else -1, if (version >= 5) readByte().toInt() else -1)
        }
    }
}

fun snapTick(tick: Int, grid: Int) = ((tick + grid / 2) / grid) * grid

val pitchNames = listOf("C", "C♯", "D", "D♯", "E", "F", "F♯", "G", "G♯", "A", "A♯", "B")
fun pitchLabel(key: Int) = pitchNames[key % 12] + (key / 12 - 1)

val scales = linkedMapOf(
    "Major" to "024579B", "Natural minor" to "023578A", "Harmonic minor" to "023578B",
    "Melodic minor" to "023579B", "Major pentatonic" to "02479", "Minor pentatonic" to "0357A",
    "Blues" to "03567A", "Dorian" to "023579A", "Phrygian" to "013578A", "Lydian" to "024679B",
    "Mixolydian" to "024579A", "Locrian" to "013568A", "Chromatic" to "0123456789AB"
)

fun inScale(key: Int, root: Int, intervals: String) =
    key in 0..127 && (key - root + 12).rem(12).digitToChar(16) in intervals

// Read a trimmed clip in local time. Editing makes this visible section independent.
fun Clip.rollNotes(): List<Note> {
    require(source.isEmpty())
    val events = notes
    if (events == null) {
        require(length <= NOTE_LIMIT) { "Split the step clip before conversion." }
        return (0 until length).mapNotNull { i ->
            val bit = (i + offset) % 16
            if (steps and (1 shl (if (reverse) 15 - bit else bit)) == 0) null
            else Note(i * STEP, STEP, note)
        }
    }
    val origin = offset * STEP.toLong()
    val span = length * STEP.toLong()
    return events.mapNotNull { n ->
        val first = max(0L, n.tick - origin)
        val last = min(span, n.end - origin)
        if (last <= first) null else n.copy(tick = first.toInt(), duration = (last - first).toInt())
    }
}

fun Clip.withNotes(events: List<Note>): Clip {
    val needed = ((events.maxOfOrNull { it.end } ?: 0) + STEP - 1) / STEP
    return copy(length = max(length, needed), notes = events, offset = 0, steps = 0, reverse = false)
}

// Short, tapered audition independent of the Android playback API.
fun audition(note: Note, rate: Int = 48000): ShortArray {
    val hz = 440.0 * 2.0.pow((note.key - 69 + note.bend / 4096.0) / 12)
    val size = rate / 5
    return ShortArray(size) { i ->
        val envelope = min(1.0, i * 200.0 / rate) * (1.0 - i.toDouble() / size)
        (60 * note.velocity * envelope * sin(2 * PI * hz * i / rate)).toInt().toShort()
    }
}

enum class PhraseEdit(val label: String) {
    Swing("Swing 60%"), Humanize("Humanize"), Half("Half time"),
    Double("Double time"), Strum("Strum"), Arpeggio("Arpeggiate")
}

// Return the selection in its original list order, even for reordered attacks.
fun PhraseEdit.applyTo(notes: List<Note>, grid: Int, random: kotlin.random.Random = kotlin.random.Random.Default): List<Note> {
    require(notes.isNotEmpty() && grid in 1..PPQ)
    val anchor = notes.minOf { it.tick }
    val ranks = IntArray(notes.size)
    if (this == PhraseEdit.Strum || this == PhraseEdit.Arpeggio) {
        for (chord in notes.indices.groupBy { notes[it].tick }.values) {
            chord.sortedBy { notes[it].key }.forEachIndexed { rank, index -> ranks[index] = rank }
        }
    }
    return notes.mapIndexed { i, n ->
        when (this) {
            PhraseEdit.Swing -> {
                val nearest = snapTick(n.tick, grid)
                if (nearest / grid % 2 == 1) n.copy(tick = nearest + grid / 5) else n
            }
            PhraseEdit.Humanize -> n.copy(tick = max(0, n.tick + random.nextInt(-14, 15)),
                velocity = (n.velocity + random.nextInt(-6, 7)).coerceIn(1, 127))
            PhraseEdit.Half -> n.copy(tick = anchor + 2 * (n.tick - anchor), duration = 2 * n.duration)
            PhraseEdit.Double -> n.copy(tick = anchor + (n.tick - anchor) / 2, duration = max(1, n.duration / 2))
            PhraseEdit.Strum -> n.copy(tick = n.tick + ranks[i] * 32)
            PhraseEdit.Arpeggio -> n.copy(tick = n.tick + ranks[i] * grid, duration = grid)
        }
    }
}
