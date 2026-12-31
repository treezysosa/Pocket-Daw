package studio.pocket

// Keep all unrelated lanes and any hidden tail beyond the current pattern.
fun Pattern.hatRoll(start: Int, repeats: Int, steps: Int = 1): Pattern {
    require(start in 0 until size && repeats in 1..8 && steps in 1..128)
    val lane = Voice.HAT.ordinal
    val hits = lanes[lane].toMutableMap()
    for (i in start until minOf(size,start+steps)) {
        hits[i] = (hits[i] ?: Strike(velocity=86)).copy(repeats=repeats)
    }
    return lane(lane,hits)
}

fun Pattern.variation(): Pattern {
    val last = size-1
    val hats = lanes[Voice.HAT.ordinal]
    val rate = if (hats[last]?.repeats == 4) 2 else 4
    val fill = hatRoll(maxOf(0,last-1),rate,2)
    val snare = Voice.SNARE.ordinal
    val pickup = maxOf(0,size-3)
    return if (pickup in lanes[snare]) fill else fill.put(snare,pickup,Strike(velocity=72))
}

fun padVelocity(ceiling: Int, verticalFraction: Float): Int {
    require(ceiling in 1..127)
    return (ceiling*(1f-.75f*verticalFraction.coerceIn(0f,1f))).toInt().coerceAtLeast(1)
}

fun Note.groove(grid:Int,swing:Int): Note {
    require(grid in 0..PPQ && swing in 0..50)
    if(grid==0) return this
    val straight=quantize(grid)
    val delay=if(straight.tick/grid%2==1) grid*swing/100 else 0
    return straight.copy(tick=(straight.tick+delay).coerceAtMost(MAX_TICK-duration))
}
