package studio.pocket

val shapes = linkedMapOf(
    "Single" to listOf(0), "Scale triad" to listOf(0,2,4),
    "Major" to listOf(0,4,7), "Minor" to listOf(0,3,7),
    "Dim" to listOf(0,3,6), "Aug" to listOf(0,4,8),
    "Sus2" to listOf(0,2,7), "Sus4" to listOf(0,5,7),
    "7" to listOf(0,4,7,10), "Maj7" to listOf(0,4,7,11),
    "m7" to listOf(0,3,7,10), "9" to listOf(0,4,7,10,14),
    "11" to listOf(0,4,7,10,14,17), "13" to listOf(0,4,7,10,14,17,21),
    "Scale seventh" to listOf(0,2,4,6), "Scale ninth" to listOf(0,2,4,6,8)
)

fun voicing(key:Int, shape:String, root:Int, scale:String, lock:Boolean,
            inversion:Int, spread:Boolean):List<Int> {
    val steps=shapes.getValue(shape)
    val tones=if(shape.startsWith("Scale ")) {
        if(!inScale(key,root,scale)) return emptyList()
        val degrees=(key..127).filter { inScale(it,root,scale) }
        steps.mapNotNull { degrees.getOrNull(it) }
    } else steps.map { key+it }
    val keys=tones.toMutableList()
    repeat(inversion % keys.size) {
        keys.add(keys.removeAt(0)+12)
        keys.sort()
    }
    if(spread && keys.size>=3) keys[1]+=12
    return keys.distinct().sorted().filter { it in 0..127 && (!lock || inScale(it,root,scale)) }
}

fun Patch.livePackets(note:Note, occurrence:Int, previous:Int, sources:Map<String,Int>) =
    layers(note,occurrence).map { zone ->
        zone.choke to Hit(0,note,Clip(0,4,gain=100),zone,previous)
            .packet(Track("Live",0,gain=80),this,sources[zone.sample] ?: -1)
    }

fun performanceTrack(notes:List<Note>, patch:Patch, color:Int, grid:Int, swing:Int=0):Track {
    val events=notes.map { it.groove(grid,swing) }.sortedBy { it.tick }
    val length=(events.maxOf { it.end }+STEP-1)/STEP
    return Track("${patch.kind.title} take",color,listOf(Clip(0,length,steps=0,gain=100,notes=events)),
        gain=80,patch=patch)
}

// Preserve running status across Android packet boundaries, including interleaved clock.
class MidiStream(private val receive:(Int,Int,Int)->Unit) {
    private var status=0
    private var first=-1
    fun feed(bytes:ByteArray) {
        for(byte in bytes) {
            val v=byte.toInt() and 255
            when {
                v>=248 -> receive(v,0,0)
                v>=128 -> { status=if(v<240) v else 0; first=-1 }
                status==0 -> continue
                status in 192..223 -> receive(status,v,0)
                first<0 -> first=v
                else -> { receive(status,first,v); first=-1 }
            }
        }
    }
}

enum class ArpOrder(val label: String) {
    UP("Ascending"), DOWN("Descending"), BOUNCE("Up and down"), OUTSIDE("Outside in")
}

fun arpCycle(keys: List<Int>, order: ArpOrder, octaves: Int): List<Int> {
    require(octaves in 1..3)
    val notes = (0 until octaves).flatMap { octave ->
        keys.map { it + octave * 12 }.filter { it in 0..127 }
    }.distinct().sorted()
    return when (order) {
        ArpOrder.UP -> notes
        ArpOrder.DOWN -> notes.reversed()
        ArpOrder.BOUNCE -> notes + notes.drop(1).dropLast(1).reversed()
        ArpOrder.OUTSIDE -> notes.indices.map { i ->
            notes[if (i % 2 == 0) i / 2 else notes.lastIndex - i / 2]
        }
    }
}

// Prefer the lower note at an equal distance. Never wrap across a MIDI boundary.
fun nearestScaleKey(key: Int, root: Int, intervals: String): Int? {
    require(key in 0..127)
    for (distance in 0..11) {
        if (inScale(key-distance,root,intervals)) return key-distance
        if (inScale(key+distance,root,intervals)) return key+distance
    }
    return null
}
