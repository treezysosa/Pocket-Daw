package studio.pocket

@JvmInline
value class Tempo(val bpm: Int) {
    init { require(bpm in 20..400) }
    fun barSeconds(beats: Int = 4): Double {
        require(beats > 0)
        return beats * 60.0 / bpm
    }
}

object NativeEngine {
    init { System.loadLibrary("pocket") }
    external fun frameAtTick(tick: Long, bpm: Int, rate: Int): Long
}
