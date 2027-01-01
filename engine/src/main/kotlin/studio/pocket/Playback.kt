package studio.pocket

import java.io.File
import java.io.RandomAccessFile
import kotlin.math.ceil

data class Wave(val rate: Int, val channels: Int, val offset: Long, val bytes: Int) {
    fun steps(bpm: Int) = ceil(bytes.toDouble() * bpm / (2 * channels * rate * 15)).toInt().coerceIn(1, END)

    companion object {
        fun inspect(file: File): Wave = RandomAccessFile(file, "r").use { f ->
            fun int() = Integer.reverseBytes(f.readInt())
            fun short() = java.lang.Short.reverseBytes(f.readShort()).toInt()
            val error = "Choose a 16-bit PCM WAV file (mono or stereo)."
            require(f.readInt() == 0x52494646) { error }
            int()
            require(f.readInt() == 0x57415645) { error }
            var rate = 0
            var channels = 0
            while (f.filePointer + 8 <= f.length()) {
                val tag = f.readInt()
                val size = int()
                val pos = f.filePointer
                require(size >= 0 && pos + size <= f.length()) { "Damaged WAV file" }
                when (tag) {
                    0x666d7420 -> {
                        require(size >= 16 && short() == 1) { error }
                        channels = short()
                        rate = int()
                        int()
                        require(channels in 1..2 && rate in 8000..192000 &&
                            short() == channels * 2 && short() == 16) { error }
                    }
                    0x64617461 -> {
                        require(channels > 0 && size in 1..MAX_MEDIA.toInt() && size % (2 * channels) == 0) { error }
                        return Wave(rate, channels, pos, size)
                    }
                }
                f.seek(pos + size + size % 2)
            }
            error(error)
        }
    }
}

// Build a complete snapshot off the callback thread. Media is shared between duplicate clips.
fun ProjectStore.prepare(p: Project, preview: Boolean = false, live: Patch? = null, reference:String?=null, streamClips:Boolean=false): Map<String,Int> {
    NativeEngine.clearSong()
    if (!preview) p.arrangement.rack.publish()
    if (!preview) p.arrangement.effects.publish()
    val sources = mutableMapOf<String, Int>()
    fun load(hash: String): Int = sources.getOrPut(hash) {
                val asset = p.assets.firstOrNull { it.hash == hash } ?: error("Missing media reference")
                require(available(asset)) { "Relink ${asset.name} in Projects." }
                val file = mediaFile(asset)
                val w = Wave.inspect(file)
                NativeEngine.wave(file.path, w.offset, w.bytes, w.channels, w.rate)
                    .also { check(it >= 0) { "Cannot load ${asset.name}" } }
            }
    // Shared random-access sources stay resident. Give each eligible sequential
    // reader its own cursor, with combined cache memory below the full PCM size.
    val uses=mutableMapOf<String,Int>()
    val resident=mutableSetOf<String>()
    if(streamClips) {
        reference?.let(resident::add)
        live?.zones?.forEach { resident.add(it.sample) }
        for(track in p.arrangement.tracks) {
            if(!preview && track.frozen.isNotEmpty()) {
                uses[track.frozen]=(uses[track.frozen]?:0)+1
                continue
            }
            track.patch?.zones?.forEach { resident.add(it.sample) }
            for(c in track.clips) if(!c.muted && c.source.isNotEmpty()) {
                uses[c.source]=(uses[c.source]?:0)+1
                if(c.offset!=0) resident.add(c.source)
            }
        }
    }
    fun clipSource(hash:String,reverse:Boolean=false,loop:Boolean=false):Int {
        val readers=uses[hash] ?: return load(hash)
        if(hash in resident || readers>8) return load(hash)
        val asset=p.assets.firstOrNull { it.hash==hash } ?: error("Missing media reference")
        val file=mediaFile(asset)
        if(file.length()<readers*1024L*1024) return load(hash)
        val w=Wave.inspect(file)
        if(w.bytes<readers*1024L*1024) return load(hash)
        return NativeEngine.streamWave(file.path,w.offset,w.bytes,w.channels,w.rate,reverse,loop)
            .also { check(it>=0) { "Cannot stream ${asset.name}. Check project media." } }
    }
    reference?.let { NativeEngine.reference(load(it)) }
    live?.zones?.forEach { z ->
        if (z.sample.isNotEmpty()) load(z.sample)
        else if (live.kind==Instrument.ATLAS || live.kind==Instrument.MOSAIC)
            sources.getOrPut("") { NativeEngine.builtin() }
    }
    var count = 0
    if (!preview) p.arrangement.publishMixer()
    p.arrangement.automation.filter { it.target<=TEMPO_LANE }.forEach { NativeEngine.automate(it.channel,it.target,it.packet()) }
    for ((id,sourceTrack) in p.arrangement.tracks.withIndex()) {
        if (!preview && sourceTrack.frozen.isNotEmpty()) {
            val hash=sourceTrack.frozen
            val wave=Wave.inspect(mediaFile(p.assets.first { it.hash==hash }))
            NativeEngine.clip(0,wave.steps(p.bpm),0,clipSource(hash),0,60,10000,0,false,false,false)
            NativeEngine.finishLane(id)
            continue
        }
        val track = if (preview) sourceTrack else sourceTrack.copy(gain=100,pan=0)
        track.patch?.let { patch ->
            for (hit in instrumentHits(track, patch)) {
                require(++count <= 65536) { "Too many instrument voices" }
                val zone = hit.zone
                val source = when {
                    zone.sample.isNotEmpty() -> load(zone.sample)
                    patch.kind == Instrument.ATLAS || patch.kind == Instrument.MOSAIC ->
                        sources.getOrPut("") { NativeEngine.builtin() }
                    else -> -1
                }
                NativeEngine.instrument(hit.tick, hit.packet(track, patch, source))
            }
        }
        for (c in track.clips) {
            if (track.patch != null && c.source.isEmpty()) continue
            if (c.muted) continue
            if (c.notes != null) {
                for (n in c.rollNotes()) {
                    if (n.muted) continue
                    require(++count <= 65536) { "Playback supports 65,536 notes per song" }
                    NativeEngine.tone(c.start * STEP.toLong() + n.tick, n.duration, n.key,
                        n.velocity, n.bend, n.modulation, n.pressure, track.gain * c.gain,
                        (track.pan + n.pan).coerceIn(-100, 100), c.fade, n.voice)
                }
                continue
            }
            val index = if (c.source.isEmpty()) -1 else clipSource(c.source,c.reverse,c.loop)
            NativeEngine.clip(c.start, c.length, c.offset, index, c.steps, c.note,
                track.gain * c.gain, track.pan, c.reverse, c.loop, c.fade)
        }
        if (!preview) NativeEngine.finishLane(id)
    }
    return sources
}

fun ProjectStore.auditionPatch(p: Project, patch: Patch, n: Note): ShortArray {
    val clip = Clip(0, 4, notes = listOf(n.copy(tick = 0, duration = PPQ)))
    val track = Track("Preview", 0, listOf(clip), patch = patch)
    NativeEngine.previewMode(true)
    try {
        prepare(p.copy(arrangement = SongLayout(listOf(track))), preview = true)
        return ShortArray(144000).also { NativeEngine.preview(it) }
    } finally {
        NativeEngine.previewMode(false)
    }
}
