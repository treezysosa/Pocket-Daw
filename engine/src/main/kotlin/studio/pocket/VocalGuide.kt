package studio.pocket

import kotlin.math.*

enum class VocalTuning(val label: String, val strength: Int, val speed: Int, val wet: Int) {
    NATURAL("Natural", 55, 20, 80),
    FOCUSED("Focused", 90, 70, 100),
    HARD("Hard tune", 100, 100, 100)
}

data class VocalPitch(val input: Int, val target: Int, val cents: Int)

// Match the native detector's ascending scale search, including lower-note ties.
fun vocalPitch(hz: Float, mask: Int): VocalPitch? {
    if (!hz.isFinite() || hz !in 60f..1100f || mask and 4095 == 0) return null
    val midi = 69 + 12 * log2(hz / 440f)
    val center = midi.toInt()
    val target = (center - 12..center + 12)
        .filter { mask and (1 shl (it % 12)) != 0 }
        .minBy { abs(it - midi) }
    return VocalPitch(midi.roundToInt(), target, ((midi - target) * 100).roundToInt())
}
