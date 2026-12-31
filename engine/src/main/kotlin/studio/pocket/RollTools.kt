package studio.pocket

import kotlin.math.roundToInt
import kotlin.random.Random

// Degree numbers follow the chosen scale, including user-defined intervals.
val progressions = listOf(listOf(1,5,6,4), listOf(6,4,1,5), listOf(2,5,1,4), listOf(1,4,5,1))

fun progressionNotes(degrees:List<Int>, tonic:Int, intervals:String, start:Int,
                     duration:Int, limit:Int):List<Note> {
    require(tonic in 0..127 && duration in 1..7*PPQ && limit in 0..MAX_TICK)
    if(start<0 || start.toLong()+duration.toLong()*degrees.size>limit) return emptyList()
    val scale=(tonic..127).filter { inScale(it,tonic%12,intervals) }
    if(intervals.length<5 || degrees.any { it !in 1..intervals.length || it+4>scale.size }) return emptyList()
    return degrees.flatMapIndexed { i,degree ->
        listOf(0,2,4).map { Note(start+i*duration,duration,scale[degree-1+it]) }
    }
}

fun List<Note>.velocityRamp(from:Int,to:Int):List<Note> {
    require(from in 1..127 && to in 1..127)
    if(isEmpty()) return emptyList()
    val start=minOf { it.tick }
    val span=(maxOf { it.tick }-start).coerceAtLeast(1)
    return map { it.copy(velocity=from+((to-from)*(it.tick-start).toDouble()/span).roundToInt()) }
}

fun List<Note>.humanized(timing:Int,dynamics:Int,limit:Int,random:Random=Random.Default):List<Note> {
    require(timing in 0..120 && dynamics in 0..32 && limit in 1..MAX_TICK)
    val offsets=groupBy { it.tick }.mapValues { (_,group) ->
        random.nextInt(-timing,timing+1).coerceIn(-group.first().tick,limit-group.maxOf { it.end })
    }
    return map { n -> n.copy(tick=n.tick+offsets.getValue(n.tick),
        velocity=(n.velocity+random.nextInt(-dynamics,dynamics+1)).coerceIn(1,127)) }
}

// Apply one delta to every selected note, or reject the gesture as a unit.
fun List<Note>.dragGroup(indices:Set<Int>,dt:Int,dk:Int,resize:Boolean,limit:Int,
                         allowed:(Int)->Boolean):Map<Int,Note> {
    val moved=mutableMapOf<Int,Note>()
    for(i in indices) {
        val n=getOrNull(i) ?: return emptyMap()
        val pitch=if(resize) n.key else n.key+dk
        val tick=if(resize) n.tick else n.tick+dt
        val duration=if(resize) n.duration+dt else n.duration
        if(tick<0 || duration<1 || tick.toLong()+duration>limit || pitch !in 0..127 ||
            (pitch!=n.key && !allowed(pitch))) return emptyMap()
        moved[i]=n.copy(tick=tick,duration=duration,key=pitch)
    }
    return moved
}
