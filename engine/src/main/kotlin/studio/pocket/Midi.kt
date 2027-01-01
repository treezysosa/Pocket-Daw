package studio.pocket

import java.io.*
import java.util.ArrayDeque

// Standard MIDI files with metrical time division. Merge synchronous tracks in clip time.
object Midi {
    private const val HEADER = 0x4d546864
    private const val TRACK = 0x4d54726b
    private const val MAX_BYTES = 32 * 1024 * 1024

    private fun DataInputStream.variable(): Int {
        var n = 0
        repeat(4) {
            val b = readUnsignedByte()
            n = (n shl 7) or (b and 127)
            if (b < 128) return n
        }
        error("Invalid MIDI delta")
    }

    private fun DataOutputStream.variable(value: Int) {
        require(value in 0..MAX_TICK)
        for (shift in 21 downTo 7 step 7) {
            if (value shr shift != 0) writeByte(((value shr shift) and 127) or 128)
        }
        writeByte(value and 127)
    }

    // The document provider may report available() == 0 even when data remains.
    // Bound every read to MTrk so malformed events cannot consume the next track.
    private class TrackInput(private val source:InputStream, private var left:Int):InputStream() {
        override fun available() = left
        override fun read():Int {
            if(left==0) return -1
            val value=source.read()
            if(value<0) throw EOFException("Truncated MIDI track")
            left--
            return value
        }
        private val scratch=ByteArray(8192)
        override fun skip(n:Long):Long {
            val count=minOf(n,left.toLong()).coerceAtLeast(0)
            var remaining=count
            while(remaining>0) {
                val got=source.read(scratch,0,minOf(remaining,scratch.size.toLong()).toInt())
                if(got<=0) throw EOFException("Truncated MIDI track")
                remaining-=got
                left-=got
            }
            return count
        }
    }

    fun read(source: InputStream): List<Note> {
        val input = DataInputStream(source.buffered())
        require(input.readInt() == HEADER && input.readInt() == 6) { "Invalid MIDI header" }
        val format = input.readUnsignedShort()
        val tracks = input.readUnsignedShort()
        val division = input.readUnsignedShort()
        require((format == 0 && tracks == 1) || (format == 1 && tracks in 1..256)) { "Choose MIDI type 0 or 1" }
        require(division in 1..32767) { "SMPTE timing is unsupported" }
        val notes = mutableListOf<Note>()
        var budget = MAX_BYTES
        repeat(tracks) {
            require(input.readInt() == TRACK) { "Missing MIDI track" }
            val size = input.readInt()
            require(size in 1..budget) { "Invalid MIDI track or MIDI data exceeds 32 MiB" }
            budget -= size
            val track=DataInputStream(TrackInput(input,size))
            decode(track, division, notes)
            track.skipBytes(track.available())
        }
        require(notes.isNotEmpty()) { "No MIDI notes found" }
        return notes.sortedBy { it.tick }
    }

    private fun decode(input: DataInputStream, division: Int, result: MutableList<Note>) = with(input) {
        var time = 0L
        var running = 0
        val active = mutableMapOf<Int, ArrayDeque<Note>>()
        val programs = IntArray(16) { -1 }
        val banks = IntArray(16) { -1 }
        val bend = IntArray(16)
        val mod = IntArray(16)
        val pressure = IntArray(16)
        var started = result.size
        while (available() > 0) {
            time += variable()
            val scaled = (time * PPQ + division / 2) / division
            require(scaled <= MAX_TICK) { "MIDI exceeds clip duration limit" }
            val tick = scaled.toInt()
            val first = readUnsignedByte()
            if (first == 255 || first == 240 || first == 247) {
                running = 0
                val type = if (first == 255) readUnsignedByte() else -1
                val length = variable()
                require(length <= available() && skipBytes(length) == length)
                if (type == 47) break
                continue
            }
            if (first >= 128) running = first
            require(running in 128..239) { "Invalid MIDI status" }
            val channel = running and 15
            val command = running shr 4
            val key = if (first < 128) first else readUnsignedByte()
            val value = if (command in 12..13) 0 else readUnsignedByte()
            require(key < 128 && value < 128)
            val id = channel * 128 + key
            when {
                command == 9 && value > 0 -> {
                    require(++started <= NOTE_LIMIT) { "Maximum $NOTE_LIMIT notes per clip" }
                    active.getOrPut(id) { ArrayDeque() }.addLast(Note(tick, 1, key, value,
                        channel, bend[channel], mod[channel], pressure[channel], program = programs[channel], bank = banks[channel]))
                }
                command == 8 || command == 9 -> active[id]?.pollFirst()?.let {
                    result.add(it.copy(duration = maxOf(1, tick - it.tick)))
                }
                command == 12 -> programs[channel] = key
                command == 11 && key == 0 -> banks[channel] = value
                command == 11 && key == 1 -> mod[channel] = value
                command == 13 -> pressure[channel] = key
                command == 14 -> bend[channel] = (key or (value shl 7)) - 8192
            }
        }
        require(active.values.all { it.isEmpty() }) { "MIDI has unterminated notes" }
    }

    private data class Event(val tick: Int, val order: Int, val bytes: ByteArray)

    fun write(output: OutputStream, notes: List<Note>, bpm: Int, beats: Int, format: Int) {
        val audible = notes.filterNot { it.muted }
        require(audible.isNotEmpty() && audible.size <= NOTE_LIMIT)
        require(format in 0..1)
        val groups = if (format == 0) listOf(audible) else
            listOf(emptyList<Note>()) + audible.groupBy { it.channel }.toSortedMap().values
        encode(output,bpm,beats,format,groups)
    }

    fun song(output:OutputStream,project:Project,parts:List<MidiPart> = project.arrangement.parts()) {
        require(parts.isNotEmpty()) { "No MIDI or drum notes to export" }
        encode(output,project.bpm,project.beats,1,listOf(emptyList<Note>())+parts.map { it.notes },
            listOf(project.name)+parts.map { it.name },project.arrangement.automation)
    }

    private fun encode(output:OutputStream,bpm:Int,beats:Int,format:Int,groups:List<List<Note>>,
                       names:List<String> = emptyList(),automation:List<Lane> = emptyList()) {
        val stream = DataOutputStream(output)
        stream.writeInt(HEADER)
        stream.writeInt(6)
        stream.writeShort(format)
        stream.writeShort(groups.size)
        stream.writeShort(PPQ)
        groups.forEachIndexed { index, group ->
            val buffer = ByteArrayOutputStream()
            val t = DataOutputStream(buffer)
            names.getOrNull(index)?.let {
                val bytes=it.toByteArray()
                t.write(byteArrayOf(0,-1,3))
                t.variable(bytes.size)
                t.write(bytes)
            }
            if (index == 0) {
                val tempo = 60000000 / bpm
                t.write(byteArrayOf(0, -1, 81, 3, (tempo shr 16).toByte(), (tempo shr 8).toByte(), tempo.toByte()))
                t.write(byteArrayOf(0, -1, 88, 4, beats.toByte(), 2, 24, 8))
            }
            val events = mutableListOf<Event>()
            if(index==0) for(lane in automation) {
                if(lane.target==TEMPO_LANE) {
                    fun tempoEvent(tick:Int,value:Int) {
                        val us=60000000/value
                        events+=Event(tick,0,byteArrayOf(-1,81,3,(us shr 16).toByte(),(us shr 8).toByte(),us.toByte()))
                    }
                    lane.points.forEachIndexed { i,point ->
                        tempoEvent(point.tick,point.value)
                        val next=lane.points.getOrNull(i+1)
                        if(next!=null && point.curve!=Curve.Step) {
                            val span=next.tick-point.tick
                            val steps=minOf(span,128,2*kotlin.math.abs(next.value-point.value))
                            for(j in 1 until steps) {
                                val tick=point.tick+(span.toLong()*j/steps).toInt()
                                tempoEvent(tick,lane.at(tick,bpm))
                            }
                        }
                    }
                }
                if(lane.target>CC_BASE) lane.points.forEach {
                    events+=Event(it.tick,1,byteArrayOf(176.toByte(),(lane.target-CC_BASE).toByte(),it.value.toByte()))
                }
            }
            for (n in group) {
                fun event(status: Int, vararg data: Int) {
                    val bytes = ByteArray(data.size + 1)
                    bytes[0] = (status + n.channel).toByte()
                    data.forEachIndexed { i, value -> bytes[i+1] = value.toByte() }
                    val off = status == 128
                    events += Event(if (off) n.end else n.tick, if (off) 0 else 1, bytes)
                }
                val bend = n.bend + 8192
                if (n.bank >= 0) event(176, 0, n.bank)
                if (n.program >= 0) event(192, n.program)
                event(224, bend and 127, bend shr 7)
                event(176, 1, n.modulation)
                event(208, n.pressure)
                event(144, n.key, n.velocity)
                event(128, n.key, 0)
            }
            var last = 0
            for (event in events.sortedWith(compareBy({ it.tick }, { it.order }))) {
                t.variable(event.tick - last)
                t.write(event.bytes)
                last = event.tick
            }
            t.write(byteArrayOf(0, -1, 47, 0))
            stream.writeInt(TRACK)
            stream.writeInt(buffer.size())
            buffer.writeTo(stream)
        }
        stream.flush()
    }
}
