package studio.pocket

import java.io.File
import java.io.RandomAccessFile
import kotlin.math.*

data class SampleMap(val peaks: FloatArray, val cuts: List<Int>, val seconds: Double,
                     val root: Int?, val bpm: Int?)

// Scan frame-aligned windows. Keep only the envelope and a short pitch probe.
fun analyzeSample(file: File): SampleMap {
    val wave = Wave.inspect(file)
    val frames = wave.bytes / (2 * wave.channels)
    val hop = wave.rate / 100
    val peaks = FloatArray(512)
    val probe = DoubleArray(min(frames,wave.rate/8))
    val attacks = mutableListOf<Int>()
    RandomAccessFile(file, "r").use { f ->
        f.seek(wave.offset)
        val buf = ByteArray(hop * wave.channels * 2)
        var floor = 0.0
        for (start in 0 until frames step hop) {
            val count = min(hop,frames-start)
            f.readFully(buf,0,count*wave.channels*2)
            var energy = 0.0
            for (i in 0 until count) {
                var sample = 0.0
                for (ch in 0 until wave.channels) {
                    val j = (i*wave.channels+ch)*2
                    val x = ((buf[j].toInt() and 255) + (buf[j+1].toInt() shl 8))/32768.0
                    sample += x/wave.channels
                    val bin = ((start+i)*512L/frames).toInt()
                    peaks[bin] = max(peaks[bin],abs(x).toFloat())
                }
                if (start+i < probe.size) probe[start+i] = sample
                energy += sample*sample/count
            }
            if (energy > max(.001,floor*5) && start-(attacks.lastOrNull() ?: -wave.rate) > wave.rate/13)
                attacks.add(start)
            floor = .7*floor + .3*energy
        }
    }
    val intervals = attacks.zipWithNext { a,b -> b-a }.sorted()
    val bpm = if (intervals.size < 2) null else {
        var tempo = wave.rate*60.0/intervals[intervals.size/2]
        while (tempo > 180) tempo /= 2
        while (tempo < 90) tempo *= 2
        tempo.roundToInt()
    }
    val stride = max(1,wave.rate/12000)
    var root: Int? = null
    var best = .72
    for (lag in wave.rate/1300..min(probe.size/3,wave.rate/45) step stride) {
        var cross = 0.0
        var power = 0.0
        for (i in lag until probe.size step stride) {
            val a = probe[i]
            val b = probe[i-lag]
            cross += 2*a*b
            power += a*a + b*b
        }
        val score = cross/(power+.00001)
        if (score > best && (root != null || score > .85)) {
            best = score + .003
            root = (69+12*log2(wave.rate/(440.0*lag))).roundToInt()
        }
    }
    val cuts = attacks.map { (10000L*it/frames).toInt() }.distinct().filter { it in 1..9999 }.take(63)
    return SampleMap(peaks,listOf(0)+cuts+10000,frames.toDouble()/wave.rate,root,bpm)
}
