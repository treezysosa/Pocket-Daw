package studio.pocket

import java.io.DataInputStream
import java.io.DataOutputStream

const val GROUP = 64
const val RETURN = 68
const val RACK_BUS = 70
const val MASTER = 71
val busNames = listOf("Group A","Group B","Group C","Group D","Return A","Return B","Rack","Master")

data class Strip(val gain: Int=100,val pan: Int=0,val width: Int=100,
                 val mute: Boolean=false,val solo: Boolean=false,val output: Int=MASTER,
                 val sendA: Int=0,val sendB: Int=0,val pre: Boolean=false,
                 val key: Int=RACK_BUS,val effects: Effects=Effects(),val latency: Int=0) {
    init {
        require(latency in 0..4096)
        require(gain in 0..150 && pan in -100..100 && width in 0..200)
        require(sendA in 0..100 && sendB in 0..100)
        require(output==MASTER || output in GROUP until RETURN)
        require(key==RACK_BUS || key in 0 until GROUP)
    }
    fun packet(silent: Boolean): Long = listOf(gain,pan+100,width,output,sendA,sendB,key,
        (if (mute || silent) 1 else 0)+(if (pre) 2 else 0)+(if (solo) 4 else 0))
        .foldRight(0L) { v,w -> (w shl 8) or v.toLong() }
    fun write(out: DataOutputStream) {
        out.writeLong(packet(false))
        effects.write(out)
        out.writeShort(latency)
    }
    companion object {
        fun read(input: DataInputStream): Strip {
            val word=input.readLong()
            fun byte(n: Int)=(word ushr (8*n)).toInt() and 255
            return Strip(byte(0),byte(1)-100,byte(2),byte(7) and 1!=0,byte(7) and 4!=0,
                byte(3),byte(4),byte(5),byte(7) and 2!=0,byte(6),Effects.read(input),input.readUnsignedShort())
                .also { require(it.packet(false)==word) }
        }
    }
}

data class Mixer(val buses: List<Strip> = List(8) { Strip() },val presets: Map<String,Strip> = emptyMap()) {
    init {
        require(buses.size==8 && buses.all { it.output==MASTER })
        require(buses.drop(4).all { it.sendA==0 && it.sendB==0 })
        require(presets.size<=64 && presets.keys.all { it.isNotBlank() && it.length<=40 })
    }
    fun write(out: DataOutputStream) {
        buses.forEach { it.write(out) }
        out.writeByte(presets.size)
        presets.forEach { (name,s) -> out.writeUTF(name); s.write(out) }
    }
    companion object {
        fun read(input: DataInputStream)=Mixer(List(8) { Strip.read(input) },
            List(input.readUnsignedByte()) { input.readUTF() to Strip.read(input) }.toMap())
    }
}

fun SongLayout.strip(id: Int): Strip = if (id>=GROUP) mixer.buses[id-GROUP] else with(tracks[id]) {
    strip.copy(gain=gain,pan=pan,mute=mute,solo=solo)
}

fun SongLayout.withStrip(id: Int,s: Strip): SongLayout {
    if(id>=GROUP) return copy(mixer=mixer.copy(buses=mixer.buses.toMutableList().apply { set(id-GROUP,s) }))
    return replace(id,tracks[id].copy(gain=s.gain,pan=s.pan,mute=s.mute,solo=s.solo,
        strip=s.copy(gain=100,pan=0,mute=false,solo=false)))
}

// Keys refer to raw sources. Keep them attached to the same source through moves and deletions.
fun SongLayout.reorder(order: List<Int>, edited: List<Track> = tracks): SongLayout {
    fun remap(s: Strip)=s.copy(key=order.indexOf(s.key).takeIf { it>=0 } ?: RACK_BUS)
    return copy(tracks=order.map { edited[it].copy(strip=remap(edited[it].strip)) },
        automation=automation.mapNotNull { lane -> if(lane.channel>=GROUP) lane else
            order.indexOf(lane.channel).takeIf { it>=0 }?.let { lane.copy(channel=it) } },
        mixer=Mixer(mixer.buses.map(::remap),mixer.presets.mapValues { remap(it.value) }))
}

fun SongLayout.publishMixer() {
    val solo=tracks.any { it.solo }
    val groups=mixer.buses.take(4).any { it.solo }
    val returns=mixer.buses.slice(4..5).any { it.solo }
    val longest=maxOf(tracks.maxOf { it.strip.latency },strip(RACK_BUS).latency)
    for(id in tracks.indices + (GROUP..MASTER)) {
        val s=strip(id)
        val silent=when {
            id<GROUP -> (solo && !s.solo) || (groups && !strip(s.output).solo) || strip(RACK_BUS).solo
            id<RETURN -> groups && !s.solo
            id<RACK_BUS -> returns && !s.solo
            id==RACK_BUS -> (solo || groups || returns) && !s.solo
            else -> false
        }
        val packet=s.packet(silent) or (if (returns && id<RETURN) 1L shl 59 else 0L)
        val compensation=if(id<GROUP || id==RACK_BUS) longest-s.latency else 0
        NativeEngine.strip(id,packet,compensation,LongArray(8) { s.effects.inserts.getOrNull(it)?.packet() ?: 0 })
    }
}

// Solo a source and its signal path without changing saved mutes or routing.
fun SongLayout.soloOnly(source: Int? = null): SongLayout {
    require(source == null || source in tracks.indices || source in GROUP until MASTER)
    return copy(
        tracks = tracks.mapIndexed { i, track -> track.copy(solo = i == source) },
        mixer = mixer.copy(buses = mixer.buses.mapIndexed { i, bus ->
            bus.copy(solo = GROUP + i == source)
        })
    )
}
