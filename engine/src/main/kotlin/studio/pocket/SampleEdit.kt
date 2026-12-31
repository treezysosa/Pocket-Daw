package studio.pocket

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.*

private const val MAX_SAMPLES=4*1024*1024
private fun buffer(count: Int): ShortArray {
    require(count in 1..MAX_SAMPLES) { "Edit must be nonempty and fit in 8 MiB." }
    return ShortArray(count)
}
private fun sample(x: Double)=x.roundToInt().coerceIn(-32768,32767).toShort()
data class Warp(val source: Int,val target: Int)

class AudioBuffer(val rate: Int,val channels: Int,val data: ShortArray) {
    val frames=data.size/channels
    init {
        require(rate in 8000..192000 && channels in 1..2 && frames>0 && data.size%channels==0)
    }
    companion object {
        fun load(file: File): AudioBuffer {
            val w=Wave.inspect(file)
            val samples=buffer(w.bytes/2)
            RandomAccessFile(file,"r").use {
                it.seek(w.offset)
                val bytes=ByteArray(minOf(w.bytes,16384))
                val pcm=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                for(start in samples.indices step pcm.capacity()) {
                    val n=minOf(samples.size-start,pcm.capacity())
                    it.readFully(bytes,0,n*2)
                    pcm.rewind()
                    pcm.get(samples,start,n)
                }
            }
            return AudioBuffer(w.rate,w.channels,samples)
        }
    }

    fun save(file: File) {
        val size=data.size*2
        val header=ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray()).putInt(size+36).put("WAVEfmt ".toByteArray()).putInt(16)
            .putShort(1).putShort(channels.toShort()).putInt(rate).putInt(rate*2*channels)
            .putShort((2*channels).toShort()).putShort(16).put("data".toByteArray()).putInt(size)
        file.outputStream().buffered().use { out ->
            out.write(header.array())
            val bytes=ByteBuffer.allocate(16384).order(ByteOrder.LITTLE_ENDIAN)
            for(i in data.indices step 8192) {
                val n=minOf(8192,data.size-i)
                bytes.asShortBuffer().put(data,i,n)
                out.write(bytes.array(),0,n*2)
            }
        }
    }

    fun section(start: Int,end: Int): AudioBuffer {
        require(start in 0 until end && end<=frames)
        return AudioBuffer(rate,channels,data.copyOfRange(start*channels,end*channels))
    }

    // Replace [start,end) with a segment. An empty range inserts at the cursor.
    fun splice(start: Int,end: Int,part: AudioBuffer?): AudioBuffer {
        require(start in 0..end && end<=frames)
        require(part==null || (part.channels==channels && part.rate==rate))
        val n=part?.data?.size ?: 0
        val out=buffer(data.size-(end-start)*channels+n)
        data.copyInto(out,0,0,start*channels)
        part?.data?.copyInto(out,start*channels)
        data.copyInto(out,start*channels+n,end*channels)
        return AudioBuffer(rate,channels,out)
    }

    fun edit(action: String,gainDb: Int=0): AudioBuffer {
        val out=buffer(data.size)
        val mean=DoubleArray(channels)
        var peak=1
        if(action=="DC removal" || action=="Normalize") {
            data.forEachIndexed { i,v ->
                mean[i%channels]+=v.toDouble()/frames
                peak=max(peak,abs(v.toInt()))
            }
        }
        val gain=10.0.pow(gainDb/20.0)
        for(i in data.indices) {
            val pos=i/channels
            val fraction=pos.toDouble()/max(1,frames-1)
            val value=data[i].toDouble()
            out[i]=sample(when(action) {
                "Reverse" -> data[(frames-1-pos)*channels+i%channels].toDouble()
                "Normalize" -> value*32767/peak
                "Fade in" -> value*fraction
                "Fade out" -> value*(1-fraction)
                "Silence" -> 0.0
                "DC removal" -> value-mean[i%channels]
                "Gain" -> value*gain
                else -> error("Unknown edit")
            })
        }
        return AudioBuffer(rate,channels,out)
    }

    fun crossfade(other: AudioBuffer): AudioBuffer {
        require(other.channels==channels && other.rate==rate)
        val out=data.clone()
        for(i in out.indices) {
            val f=(i/channels).toDouble()/max(1,frames-1)
            out[i]=sample(data[i]*(1-f)+other.data[(i/channels%other.frames)*channels+i%channels]*f)
        }
        return AudioBuffer(rate,channels,out)
    }

    fun resample(length: Int): AudioBuffer {
        require(length in 1..MAX_SAMPLES/channels)
        val out=buffer(length*channels)
        for(i in out.indices) {
            val x=(i/channels).toDouble()*frames/length
            val j=x.toInt()*channels+i%channels
            val k=min(j+channels,data.lastIndex-channels+1+i%channels)
            out[i]=sample(data[j]+(data[k]-data[j])*(x-x.toInt()))
        }
        return AudioBuffer(rate,channels,out)
    }

    fun stretch(length: Int,pitch: Int,mode: Int,markers: List<Warp> = emptyList()): AudioBuffer {
        require(length in 1..MAX_SAMPLES/channels) { "Result exceeds 8 MiB." }
        val out=buffer(length*channels)
        for((a,b) in (listOf(Warp(0,0))+markers+Warp(frames,length)).zipWithNext()) {
            val n=b.source-a.source
            val m=b.target-a.target
            require(n>0 && m>0 && m*4>=n && n*4>=m && b.source<=frames && b.target<=length) {
                "Keep markers in order and segment lengths within 25–400%."
            }
            check(NativeEngine.stretch(data,a.source,n,out,a.target,m,rate,channels,pitch,mode)) {
                "Stretch failed. Try a shorter range."
            }
        }
        return AudioBuffer(rate,channels,out)
    }
}

fun beatMarkers(cuts: List<Int>,frames: Int,rate: Int,bpm: Int): List<Warp> {
    val beat=rate*60.0/bpm
    val points=mutableListOf<Warp>()
    var last=Warp(0,0)
    for(cut in cuts.sorted()) {
        val target=((cut/beat).roundToInt()*beat).roundToInt()
        val n=cut-last.source
        val m=target-last.target
        if(n<rate/20 || m<=0 || target>=frames || cut>=frames || n*4<m || m*4<n) continue
        if((frames-target)*4<frames-cut || (frames-cut)*4<frames-target) continue
        last=Warp(cut,target)
        points.add(last)
    }
    return points
}

fun equalCuts(frames: Int, count: Int): List<Int> {
    require(count in 2..64 && frames >= count)
    return (1 until count).map { (frames.toLong() * it / count).toInt() }
}

// Search within 3 ms, never crossing a neighboring cut's midpoint.
// Minimize the worst sample on either side across all channels.
fun AudioBuffer.quietCuts(cuts: List<Int>): List<Int> {
    val edges = listOf(0) + cuts + frames
    require(cuts.size <= 63 && edges.zipWithNext().all { (a,b) -> a < b })
    val radius = rate * 3 / 1000
    fun cost(at: Int): Int {
        var peak = 0
        for (i in (at-1)*channels until (at+1)*channels)
            peak = max(peak, abs(data[i].toInt()))
        return peak
    }
    return cuts.mapIndexed { i, cut ->
        val lo = cut - min(radius, (cut - edges[i] - 1) / 2)
        val hi = cut + min(radius, (edges[i+2] - cut - 1) / 2)
        var best = cut
        var score = cost(cut)
        for (at in lo..hi) {
            val value = cost(at)
            if (value < score || (value == score && abs(at-cut) < abs(best-cut))) {
                best = at
                score = value
            }
        }
        best
    }
}

fun AudioBuffer.fitBeats(start: Int, end: Int, bpm: Int, beats: Int): Int? {
    require(start in 0 until end && end <= frames && bpm > 0 && beats in 1..64)
    val length = (rate * 60.0 * beats / bpm).roundToInt()
    val n = end - start
    return length.takeIf { it * 4L >= n && it <= n * 4L &&
        frames - n + it <= MAX_SAMPLES / channels }
}
