package studio.pocket

import java.io.*

const val END = 16_000_000

// One unit is a sixteenth note. Splits keep the source phase in offset.
data class Clip(
    val start: Int, val length: Int, val source: String = "",
    val steps: Int = 1, val note: Int = 60, val offset: Int = 0,
    val gain: Int = 80, val muted: Boolean = false, val reverse: Boolean = false,
    val loop: Boolean = false, val fade: Boolean = false,
    val notes: List<Note>? = null, val takeGroup: Long = 0
) {
    val end get() = start + length
    init {
        require(start in 0 until END && length in 1..END - start && offset in 0..END)
        require(steps in 0..65535 && note in 0..127 && gain in 0..150)
        require(notes == null || (source.isEmpty() && notes.size <= NOTE_LIMIT))
        require(source.isEmpty() || source.matches(Regex("[a-f0-9]{64}")))
    }
    fun split(at: Int): List<Clip> {
        require(at in start + 1 until end)
        return listOf(copy(length = at - start),
            copy(start = at, length = end - at, offset = offset + at - start))
    }
    fun joins(next: Clip) = end == next.start && offset + length == next.offset &&
        next.copy(start = start, length = length, offset = offset) == this
}

data class Track(
    val name: String, val color: Int, val clips: List<Clip> = emptyList(),
    val mute: Boolean = false, val solo: Boolean = false, val gain: Int = 90, val pan: Int = 0, val patch: Patch? = null,
    val strip: Strip = Strip(), val frozen: String = ""
) {
    init {
        require(frozen.isEmpty() || frozen.matches(Regex("[0-9a-f]{64}")))
        require(name.isNotBlank() && name.length <= 40 && color in 0..7)
        require(clips.size <= 2048 && gain in 0..150 && pan in -100..100)
    }
}

data class SongLayout(
    val tracks: List<Track> = listOf(Track("Track 1", 0), Track("Track 2", 1), Track("Track 3", 2)),
    val markers: Map<Int, String> = emptyMap(),
    val rack: Rack = Rack(), val presets: Map<String, Patch> = emptyMap(),
    val effects: Effects = Effects(), val mixer: Mixer = Mixer(),
    val automation: List<Lane> = emptyList()
) {
    init {
        require(automation.size<=256 && automation.all { it.channel>=GROUP || it.channel<tracks.size })
        require(automation.distinctBy { it.channel to it.target }.size==automation.size)
        require(presets.size <= 64 && presets.keys.all { it.isNotBlank() && it.length <= 40 })
        require(tracks.size in 1..64 && tracks.sumOf { it.clips.size } <= 2048)
        require(markers.size <= 512 && markers.all { it.key in 0 until END && it.value.isNotBlank() && it.value.length <= 40 })
    }

    fun replace(index: Int, track: Track) = copy(tracks = tracks.toMutableList().apply { set(index, track) })

    fun move(row: Int, index: Int, dest: Int, at: Int): SongLayout {
        val source = tracks[row]
        val clip = source.clips[index]
        val moved = clip.copy(start = at.coerceIn(0, END - clip.length))
        if (row == dest) return replace(row, source.copy(clips = source.clips.toMutableList().apply { set(index, moved) }))
        val target = tracks[dest]
        return replace(row, source.copy(clips = source.clips.toMutableList().apply { removeAt(index) }))
            .replace(dest, target.copy(clips = target.clips + moved))
    }

    fun uses(hash: String) = presets.values.any { it.uses(hash) } || tracks.any { t -> t.frozen == hash || t.patch?.uses(hash) == true || t.clips.any { it.source == hash } }

    internal fun write(out: DataOutputStream) = with(out) {
        writeInt(tracks.size)
        for (t in tracks) {
            writeUTF(t.name)
            writeInt(t.color)
            writeBoolean(t.mute)
            writeBoolean(t.solo)
            writeInt(t.gain)
            writeInt(t.pan)
            writeInt(t.clips.size)
            for (c in t.clips) {
                writeInt(c.start)
                writeInt(c.length)
                writeUTF(c.source)
                writeInt(c.steps)
                writeInt(c.note)
                writeInt(c.offset)
                writeInt(c.gain)
                writeBoolean(c.muted)
                writeBoolean(c.reverse)
                writeBoolean(c.loop)
                writeBoolean(c.fade)
                writeInt(c.notes?.size ?: -1)
                c.notes?.forEach { it.write(out) }
                writeLong(c.takeGroup)
            }
            writeBoolean(t.patch != null)
            t.patch?.write(out)
            t.strip.write(out)
            writeUTF(t.frozen)
        }
        writeInt(markers.size)
        markers.forEach { (at, name) -> writeInt(at); writeUTF(name) }
        rack.write(out)
        writeInt(presets.size)
        presets.forEach { (name, patch) -> writeUTF(name); patch.write(out) }
        effects.write(out)
        mixer.write(out)
        writeInt(automation.size)
        automation.forEach { it.write(out) }
    }

    companion object {
        internal fun read(input: DataInputStream, version: Int): SongLayout = with(input) {
            fun count(max: Int) = readInt().also { require(it in 0..max) }
            val tracks = List(count(64)) {
                val name = readUTF()
                val color = readInt()
                val mute = readBoolean()
                val solo = readBoolean()
                val gain = readInt()
                val pan = readInt()
                val clips = List(count(2048)) {
                    Clip(readInt(), readInt(), readUTF(), readInt(), readInt(), readInt(),
                        readInt(), readBoolean(), readBoolean(), readBoolean(), readBoolean(),
                        if (version < 3) null else when (val n = readInt()) {
                            -1 -> null
                            in 0..NOTE_LIMIT -> List(n) { Note.read(input, version) }
                            else -> error("Invalid note count")
                        }, if (version>=8) readLong() else 0)
                }
                Track(name, color, clips, mute, solo, gain, pan, if (version >= 5 && readBoolean()) Patch.read(input) else null,
                    if (version>=7) Strip.read(input) else Strip(), if (version>=7) readUTF() else "")
            }
            SongLayout(tracks, List(count(512)) { readInt() to readUTF() }.toMap(),
                if (version >= 4) Rack.read(input) else Rack(),
                if (version >= 5) List(count(64)) { readUTF() to Patch.read(input) }.toMap() else emptyMap(),
                if (version >= 6) Effects.read(input) else Effects(),
                if (version>=7) Mixer.read(input) else Mixer(),
                if (version>=9) List(count(256)) { Lane.read(input) } else emptyList())
        }
    }
}
