package studio.pocket

import java.io.DataInputStream
import java.io.DataOutputStream
import kotlin.math.roundToInt

enum class Curve { Linear, Smooth, Step, Exponential }
enum class Ride { Read, Write, Touch, Latch }
data class Knot(val tick:Int, val value:Int, val curve:Curve=Curve.Linear)
data class Control(val id:Int, val name:String, val base:Int, val range:IntRange=0..100)

// Stable IDs shared with automation.hpp. Inserts follow slot positions.
const val TEMPO_LANE=57
const val CC_BASE=58
fun SongLayout.controls(channel:Int,bpm:Int):List<Control> = buildList {
    val s=strip(channel)
    add(Control(0,"Volume",s.gain,0..150))
    add(Control(1,"Pan",s.pan,-100..100))
    add(Control(2,"Width",s.width,0..200))
    if(channel==MASTER) add(Control(TEMPO_LANE,"Tempo · BPM",bpm,20..400))
    if(channel==MASTER) for(cc in 1..119) add(Control(CC_BASE+cc,"MIDI out · CC $cc",0,0..127))
    if(channel<RETURN) {
        add(Control(3,"Send A",s.sendA))
        add(Control(4,"Send B",s.sendB))
    }
    tracks.getOrNull(channel)?.takeIf { it.frozen.isEmpty() }?.patch?.let {
        add(Control(5,"Cutoff",it[Param.CUTOFF]))
        add(Control(6,"Resonance",it[Param.RESONANCE]))
        if(it.kind in listOf(Instrument.FLUX,Instrument.HALO,Instrument.PRISM,Instrument.LUMEN,Instrument.CITRON)) {
            add(Control(7,"Pitch · cents",0,-1200..1200))
            add(Control(8,"Modulation · CC1",0,0..127))
        }
    }
    fun slots(fx:Effects,base:Int,label:String) {
        fx.inserts.forEachIndexed { i,v ->
            val name="$label ${i+1} · ${v.type.name}"
            add(Control(base+3*i,"$name · ${v.type.first}",v.amount))
            add(Control(base+3*i+1,"$name · ${v.type.second}",v.tone))
            add(Control(base+3*i+2,"$name · Wet",v.wet))
        }
    }
    slots(s.effects,9,"FX")
    if(channel==MASTER) slots(effects,33,"Playlist")
}

const val POINT_CAP=4096
data class Lane(val channel:Int,val target:Int,val points:List<Knot> = emptyList()) {
    init {
        require(channel in 0..MASTER && (target in 0 until TEMPO_LANE || channel==MASTER && (target==TEMPO_LANE || target-CC_BASE in 1..119)) && points.size<=POINT_CAP)
        val range=when(target) { 0->0..150;1->-100..100;2->0..200;7->-1200..1200;8->0..127;TEMPO_LANE->20..400;in CC_BASE+1..CC_BASE+119->0..127;else->0..100 }
        var prev=-1
        for(p in points) {
            require(p.tick in (prev+1)..MAX_TICK && p.value in range)
            prev=p.tick
        }
    }
    fun at(tick:Int,base:Int):Int {
        val index=points.binarySearchBy(tick) { it.tick }
        if(index>=0) return points[index].value
        val right=-index-1
        if(right==0) return base
        val a=points[right-1]
        val b=points.getOrNull(right) ?: return a.value
        val x=(tick-a.tick).toDouble()/(b.tick-a.tick)
        val f=when(a.curve) {
            Curve.Linear->x
            Curve.Step->0.0
            Curve.Smooth->x*x*(3-2*x)
            Curve.Exponential->x*x
        }
        return (a.value+(b.value-a.value)*f).roundToInt()
    }
    fun replace(start:Int,end:Int,add:List<Knot>):Lane {
        val map=points.filterNot { it.tick in start..end }.associateByTo(sortedMapOf()) { it.tick }
        add.forEach { map[it.tick]=it }
        return copy(points=map.values.toList())
    }
    fun packet()=IntArray(points.size*3) { i ->
        val p=points[i/3]
        when(i%3) { 0->p.tick;1->p.value;else->p.curve.ordinal }
    }
    fun write(out:DataOutputStream) {
        out.writeByte(channel); out.writeByte(target); out.writeShort(points.size)
        points.forEach { out.writeInt(it.tick); out.writeShort(it.value); out.writeByte(it.curve.ordinal) }
    }
    companion object {
        fun read(input:DataInputStream)=with(input) {
            Lane(readUnsignedByte(),readUnsignedByte(),List(readUnsignedShort().also { require(it<=POINT_CAP) }) {
                Knot(readInt(),readShort().toInt(),Curve.entries[readUnsignedByte()])
            })
        }
    }
}

fun SongLayout.withLane(lane:Lane):SongLayout {
    val other=automation.filterNot { it.channel==lane.channel && it.target==lane.target }
    return copy(automation=if(lane.points.isEmpty()) other else other+lane)
}

// Each pass replaces only the covered interval. Touch restores the old curve on release.
class Pass(val original:Lane,val mode:Ride,val base:Int,val curve:Curve=Curve.Linear) {
    var lane=original
        private set
    var active=false
        private set
    var value=base
        private set
    private var last=0
    fun sample(tick:Int,input:Int?=null) {
        if(mode==Ride.Read || (!active && input==null && mode!=Ride.Write)) return
        if(input!=null) value=input
        if(!active) {
            last=tick
            if(tick>0 && lane.points.any { it.tick<tick }) {
                val prior=Knot(tick-1,lane.at(tick-1,base))
                lane=lane.replace(tick-1,tick-1,listOf(prior))
            }
        }
        active=true
        val keep=lane.points.lastOrNull { it.tick<=last }
        val from=if(last<tick && keep!=null) last+1 else tick
        if(keep!=null && keep.value==value && keep.tick==last && last<tick &&
            lane.points.lastOrNull { it.tick<last }?.value==value) {
            lane=lane.replace(last,tick,listOf(Knot(tick,value,curve)))
        } else {
            lane=lane.replace(from,tick,listOf(Knot(tick,value,curve)))
        }
        last=tick
    }
    fun release(tick:Int) {
        if(!active || mode!=Ride.Touch) return
        val end=maxOf(tick,last+1).coerceAtMost(MAX_TICK)
        lane=lane.replace(last+1,end,listOf(Knot(end,original.at(end,base))))
        active=false
    }
}

// Clamp the group once so relative spacing and value differences survive.
fun Lane.shiftPoints(selected: Set<Int>, ticks: Int, delta: Int, range: IntRange): List<Knot>? {
    val moving = points.filter { it.tick in selected }
    if (moving.isEmpty()) return null
    val dt = ticks.coerceIn(-moving.first().tick, MAX_TICK-moving.last().tick)
    val dv = delta.coerceIn(range.first-moving.minOf { it.value }, range.last-moving.maxOf { it.value })
    val shifted = moving.map { it.copy(tick=it.tick+dt,value=it.value+dv) }
    if (dt != 0 && shifted.any { p ->
        p.tick !in selected && points.binarySearchBy(p.tick) { it.tick } >= 0
    }) return null
    return shifted
}

enum class LaneEdit(val label: String) {
    RAMP("Ramp"), INVERT("Invert"), REVERSE("Reverse values"), FLAT("Flatten")
}

fun Lane.reshape(selected: Set<Int>, edit: LaneEdit, range: IntRange): Lane {
    val group = points.filter { it.tick in selected }
    if (group.size < 2) return this
    val first = group.first()
    val last = group.last()
    val updated = group.mapIndexed { index, point ->
        when (edit) {
            LaneEdit.RAMP -> {
                val t = (point.tick-first.tick).toDouble() / (last.tick-first.tick)
                point.copy(value=(first.value+(last.value-first.value)*t).roundToInt(),
                    curve=if (point==last) point.curve else Curve.Linear)
            }
            LaneEdit.INVERT -> point.copy(value=range.first+range.last-point.value)
            LaneEdit.REVERSE -> point.copy(value=group[group.lastIndex-index].value)
            LaneEdit.FLAT -> point.copy(value=first.value)
        }
    }
    return replace(1,0,updated)
}
