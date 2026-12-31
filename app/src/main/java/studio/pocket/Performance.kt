package studio.pocket

import android.app.Application
import androidx.compose.runtime.*

class Performance(private val library:Library) {
    private val prefs=library.getApplication<Application>().getSharedPreferences("controllers",0)
    private val kit=factory(Instrument.VOLT).values.first()
    val sounds=mapOf("Volt banks" to kit.copy(zones=List(64) { i ->
        val key=36+i
        kit.zones[i%16].copy(root=key,low=key,high=key,tune=i/16*3)
    })) + Instrument.entries.flatMap { factory(it).toList() }.toMap() +
        library.current.arrangement.presets.filterValues { it.kind==Instrument.VOLT }.mapKeys { "Saved · ${it.key}" } +
        library.current.arrangement.tracks.mapIndexedNotNull { i,t -> t.patch?.let { "${i+1} · ${t.name}" to it } }.toMap()
    val kits = sounds.filter { (name,patch) -> patch.kind==Instrument.VOLT && name!="Circuit" }.keys.toList()
    val sampleNames = library.current.assets.associate { it.hash to it.name.substringAfterLast('/').substringBeforeLast('.') }
    var touchVelocity by mutableStateOf(false)
    var padSwing by mutableIntStateOf(0)
    var sound by mutableStateOf("Copper lead")
    val patch get()=sounds.getValue(sound).set(Param.ARP,0)
    var sources=emptyMap<String,Int>()
    var pads by mutableStateOf(false)
    var base by mutableIntStateOf(60)
    var root by mutableIntStateOf(0)
    var scale by mutableStateOf("Major")
    var lock by mutableStateOf(false)
    var guide by mutableStateOf(false)
    var order by mutableStateOf(ArpOrder.UP)
    var octaves by mutableIntStateOf(1)
    var shape by mutableStateOf("Single")
    var inversion by mutableIntStateOf(0)
    var spread by mutableStateOf(false)
    var style by mutableStateOf("Together")
    var interval by mutableIntStateOf(STEP)
    var velocity by mutableIntStateOf(100)
    var sustain by mutableStateOf(false)
    var bend by mutableIntStateOf(0)
    var mod by mutableIntStateOf(0)
    var backing by mutableStateOf(false)
    var click by mutableStateOf(false)
    var snap by mutableStateOf(true)
    var rate by mutableIntStateOf(0)
    var writing by mutableStateOf(false)
    var status by mutableStateOf("Enable audio to play")
    var profile by mutableIntStateOf(prefs.getInt("profile",1))
    var channel by mutableIntStateOf(prefs.getInt("channel$profile",0))
    var cc by mutableIntStateOf(prefs.getInt("cc$profile",-1))
    var transpose by mutableIntStateOf(prefs.getInt("shift$profile",0))
    var learning by mutableStateOf(false)
    var clockSync by mutableStateOf(false)
    var send:(Int,Int,Int)->Unit={_,_,_->}
    private var pulses=0L
    private var origin=0L
    private var serial=0
    private var previous=60
    private data class Finger(val keys:List<Int>,val velocity:Int,val channel:Int,
        var next:Long,var index:Int=0,val tokens:MutableList<Int> = mutableListOf())
    private val fingers=mutableMapOf<Long,Finger>()
    private val deferred=mutableSetOf<Int>()
    val sounding=mutableStateMapOf<Int,Note>()
    private val take=mutableListOf<Note>()
    private val starts=mutableMapOf<Int,Long>()
    private fun tick()=NativeEngine.songTick()
    private fun clock()=if(clockSync) pulses*PPQ/24 else tick()
    fun press(id:Long,key:Int,v:Int=velocity,ch:Int=(channel-1).coerceAtLeast(0)) {
        if(rate<=0) return
        lift(id)
        val keys=if(pads) listOf(key) else {
            val intervals=scales.getValue(scale)
            val anchor=if(guide) nearestScaleKey(key,root,intervals) ?: return else key
            val chord=voicing(anchor,shape,root,intervals,lock,inversion,spread)
            if(style=="Arp") arpCycle(chord,order,octaves) else chord
        }
        if(keys.isEmpty()) return
        fingers[id]=Finger(keys,v,ch,clock())
        pump()
    }
    fun pump() {
        if(rate<=0) return
        if(fingers.isEmpty()) return
        val now=clock()
        for(f in fingers.values) {
            if(now<f.next) continue
            val repeating=style=="Arp" || style=="Repeat"
            if(repeating) { f.tokens.forEach(::end); f.tokens.clear() }
            val keys=if(style=="Together") f.keys else listOf(f.keys[f.index%f.keys.size])
            for(key in keys) {
                val n=Note(0,STEP,key,f.velocity,f.channel,bend,mod)
                val token=++serial
                val packets=patch.livePackets(n,token,previous,sources)
                if(packets.isEmpty()) { status="No zone for ${pitchLabel(key)}"; continue }
                if(!packets.all { NativeEngine.live(token,it.first,it.second) }) {
                    status="Voice queue full"
                    continue
                }
                previous=key
                sounding[token]=n
                f.tokens.add(token)
                if(writing) starts[token]=tick()-origin
                send(144+f.channel,key,f.velocity)
            }
            f.index++
            f.next=when {
                repeating -> maxOf(now+1,f.next+interval)
                style=="Strum" && f.index<f.keys.size -> now+60
                else -> Long.MAX_VALUE
            }
        }
    }
    fun lift(id:Long) {
        val f=fingers.remove(id) ?: return
        if(sustain && !pads) deferred.addAll(f.tokens) else f.tokens.forEach(::end)
    }
    private fun end(token:Int) {
        val n=sounding.remove(token) ?: return
        NativeEngine.live(-token)
        send(128+n.channel,n.key,0)
        val start=starts.remove(token) ?: return
        if(take.size>=NOTE_LIMIT || start>=MAX_TICK) { status="Take limit reached"; return }
        val duration=(tick()-origin-start).coerceIn(30L.coerceAtMost(MAX_TICK-start),MAX_TICK-start)
        take.add(n.copy(tick=start.toInt(),duration=duration.toInt()))
    }
    fun pedal(on:Boolean) {
        sustain=on
        if(!on) { deferred.forEach(::end); deferred.clear() }
    }
    fun panic() {
        fingers.clear()
        deferred.clear()
        sustain=false
        sounding.keys.toList().forEach(::end)
        NativeEngine.live(0)
        expression(0,0)
    }
    fun expression(b:Int,m:Int) {
        bend=b; mod=m
        NativeEngine.expression(b,m)
    }
    fun record() {
        if(rate<=0 || writing) return
        val song=library.current.arrangement
        if(song.tracks.size>=64 || song.tracks.sumOf { it.clips.size }>=2048) {
            status="Playlist full"; return
        }
        panic()
        origin=if(backing) 0 else tick()
        take.clear()
        writing=true
        status="Recording · ${library.current.bpm} BPM"
    }
    fun finish() {
        panic()
        if(!writing) return
        writing=false
        if(take.isEmpty()) { status="No notes recorded"; return }
        val song=library.current.arrangement
        val track=performanceTrack(take,patch.set(Param.CHANNEL,0),song.tracks.size%8,if(snap) interval else 0,if(pads) padSwing else 0)
        library.arrange(song.copy(tracks=song.tracks+track))
        status=if(take.size==1) "Saved 1 note to Playlist" else "Saved ${take.size} notes to Playlist"
    }
    fun stop() {
        finish()
        rate=0
    }
    fun nextProfile() {
        panic()
        learning=false
        profile=profile%4+1
        prefs.edit().putInt("profile",profile).apply()
        cc=prefs.getInt("cc$profile",-1)
        transpose=prefs.getInt("shift$profile",0)
        channel=prefs.getInt("channel$profile",0)
    }
    fun saveMapping() {
        prefs.edit().putInt("cc$profile",cc).putInt("channel$profile",channel).putInt("shift$profile",transpose).apply()
    }
    fun midi(s:Int,a:Int,b:Int) {
        if(rate<=0) return
        when(s) {
            248 -> { pulses++; if(clockSync) pump(); return }
            250,251 -> { if(!writing) { pulses=0; record() }; return }
            252 -> { finish(); return }
            255 -> { panic(); return }
        }
        val ch=s and 15
        if(channel!=0 && channel!=ch+1) return
        val id= -1L-ch*128-a
        when(s shr 4) {
            8 -> lift(id)
            9 -> if(b==0) lift(id) else if(a+transpose in 0..127) press(id,a+transpose,if(cc<0) b else velocity,ch)
            11 -> when(a) {
                64 -> pedal(b>=64)
                120,123 -> panic()
                else -> {
                    if(learning) { cc=a; learning=false; saveMapping() }
                    if(a==cc) velocity=b.coerceAtLeast(1)
                    else if(a==1) expression(bend,b)
                }
            }
            14 -> expression(a+128*b-8192,mod)
        }
    }
}
