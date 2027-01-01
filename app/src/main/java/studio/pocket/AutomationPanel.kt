package studio.pocket

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import android.media.midi.MidiDeviceInfo
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import kotlin.math.*

@Composable
private fun LaneMenu(label:String,enabled:Boolean,items:Map<Int,String>,choose:(Int)->Unit) {
    var show by remember { mutableStateOf(false) }
    Box {
        Tool(label,enabled) { show=true }
        DropdownMenu(show,{show=false}) {
            items.forEach { (key,name) -> DropdownMenuItem({Text(name)}, { show=false; choose(key) }) }
        }
    }
}

@Composable
internal fun AutomationPanel(library:Library,open:Boolean,paused:Boolean,beat:Double,exit:()->Unit) {
    val context=LocalContext.current
    val ports=remember { MidiPorts(context) }
    var midiChannel by remember { mutableIntStateOf(1) }
    val sent=remember { mutableMapOf<Int,Int>() }
    DisposableEffect(ports) {
        ports.start()
        onDispose { ports.dispose() }
    }
    val project=library.current
    val song=project.arrangement
    var channel by remember { mutableIntStateOf(MASTER) }
    val id=if(channel<GROUP && channel !in song.tracks.indices) MASTER else channel
    var target by remember { mutableIntStateOf(0) }
    val controls=remember(song,id,project.bpm) { song.controls(id,project.bpm) }
    val control=controls.find { it.id==target } ?: controls.first()
    val original=song.automation.find { it.channel==id && it.target==control.id } ?: Lane(id,control.id)
    val tick=(beat*PPQ).toInt().coerceIn(0,MAX_TICK)
    val looping=library.playRange.end>0
    var mode by remember(looping) { mutableStateOf(Ride.Read) }
    var curve by remember { mutableStateOf(Curve.Linear) }
    var recordCurve by remember { mutableStateOf(Curve.Linear) }
    var grid by remember { mutableIntStateOf(STEP) }
    var span by remember { mutableIntStateOf(project.beats*PPQ*2) }
    var start by remember { mutableIntStateOf(0) }
    val left=if(open) tick/span*span else start
    var selected by remember(id,control.id) { mutableStateOf(setOf<Int>()) }
    var multi by remember { mutableStateOf(false) }
    var clipboard by remember(control.id) { mutableStateOf(emptyList<Knot>()) }
    var draft by remember(open,id,control.id) { mutableStateOf<Lane?>(null) }
    val lane=draft ?: original
    val marked=lane.points.filter { it.tick in selected }
    val pass=remember(open,id,control.id,mode,recordCurve) { Pass(original,if(control.id==TEMPO_LANE) Ride.Read else mode,control.base,recordCurve) }
    var full by remember(open) { mutableStateOf(false) }
    fun commit(next:Lane) {
        if(next==original) return
        if(song.automation.size>=256 && original.points.isEmpty()) { library.message="Project limit of 256 lanes reached"; return }
        library.arrange(library.current.arrangement.withLane(next))
    }
    fun capture(input:Int?=null,release:Boolean=false) {
        if(control.id==TEMPO_LANE || !open || paused || full || mode==Ride.Read) return
        try {
            if(release) pass.release(tick) else pass.sample(tick,input)
            draft=pass.lane
            if(pass.active) NativeEngine.ride(id,control.id,pass.value) else NativeEngine.ride(-1,0,0)
        } catch(_:IllegalArgumentException) {
            full=true
            NativeEngine.ride(-1,0,0)
        }
    }
    DisposableEffect(open) {
        onDispose {
            if(open) {
                NativeEngine.ride(-1,0,0)
                if(project.id==library.current.id && pass.lane!=pass.original) commit(pass.lane)
            }
        }
    }
    LaunchedEffect(open,tick,paused) { if(open) capture() }
    LaunchedEffect(ports.label,midiChannel,open) { sent.clear() }
    LaunchedEffect(tick,open,paused,ports.label,midiChannel,draft) {
        if(open && !paused) {
            fun transmit(l:Lane) {
                if(l.target<=CC_BASE || l.points.isEmpty() || tick<l.points.first().tick) return
                val value=l.at(tick,0)
                val cc=l.target-CC_BASE
                if(sent.put(cc,value)!=value) ports.transmit(175+midiChannel,cc,value)
            }
            song.automation.filterNot { it.channel==lane.channel && it.target==lane.target }.forEach(::transmit)
            transmit(lane)
        }
    }
    BackHandler(onBack=exit)
    Tools {
        Tool("‹ Mixer",click=exit)
        Text("Automation",fontSize=22.sp)
        LaneMenu(song.channelName(id),!open,(song.tracks.indices+(GROUP..MASTER)).associateWith {
            val n=song.automation.count { lane -> lane.channel==it }
            song.channelName(it)+if(n>0) " · $n" else ""
        }) { channel=it; target=0 }
        LaneMenu(control.name,!open,controls.associate { c ->
            c.id to c.name+if(song.automation.any { it.channel==id && it.target==c.id }) " •" else ""
        }) { target=it }
    }
    Tools {
        if(looping) Text("Clear the Playlist loop to write automation") else if(control.id==TEMPO_LANE) Text("Draw tempo while stopped") else Ride.entries.forEach { m ->
            Tool(if(m==mode) "✓ $m" else m.name,!open) { mode=m }
        }
        Text("${lane.points.size} points",color=Mint)
        if(mode!=Ride.Read && control.id!=TEMPO_LANE) Tool("Record · $recordCurve",!open) {
            recordCurve=Curve.entries[(recordCurve.ordinal+1)%Curve.entries.size]
        }
    }
    if(control.id>CC_BASE || song.automation.any { it.target>CC_BASE }) {
        Tools {
            Tool("Channel $midiChannel",!open) { midiChannel=midiChannel%16+1 }
            Tool(ports.label) { ports.close() }
            for(device in ports.devices) for(port in device.ports) {
                if(port.type==MidiDeviceInfo.PortInfo.TYPE_INPUT)
                    Tool(portTitle(device,port)) { ports.connect(device,port) }
            }
        }
        Text("Select an Android MIDI output to transmit CC lanes while this editor is open.")
    }
    val value=if(!open && marked.isNotEmpty()) marked.last().value else lane.at(if(open) tick else left,control.base)
    val range=control.range
    Text(when {
        full -> "Lane full · stop and remove points"
        !open -> "Beats ${left/PPQ+1} – ${(left+span)/PPQ}    ·    ${control.name}   $value"
        control.id==TEMPO_LANE || mode==Ride.Read -> "Reading   ·   $value"
        pass.active -> "Writing   ·   $value"
        else -> "Move the fader to record   ·   $value"
    },color=if(open && pass.active) Color(0xFFFF9483) else Mint)
    Canvas(Modifier.fillMaxWidth().height(194.dp).background(Panel,RoundedCornerShape(15.dp))
        .semantics { contentDescription="Automation curve" }
        .pointerInput(open,original,left,span,grid,multi,curve) {
            if(open) return@pointerInput
            awaitEachGesture {
                var pick:Int?=null
                var offset=0
                var moved=emptySet<Int>()
                var blocked=false
                do {
                    val e=awaitPointerEvent()
                    val c=e.changes.first()
                    val x=c.position.x/size.width
                    val y=c.position.y/size.height
                    val t=snapTick(left+(x.coerceIn(0f,1f)*span).roundToInt(),grid).coerceIn(0,MAX_TICK)
                    val v=(range.last-y*(range.last-range.first)).roundToInt().coerceIn(range)
                    if(!c.previousPressed) {
                        val near=original.points.minByOrNull { abs(it.tick-t) }?.takeIf {
                            abs(it.tick-t).toFloat()/span*size.width<16.dp.toPx()
                        }
                        pick=near?.tick
                        if(multi) {
                            if(near!=null) selected=if(near.tick in selected) selected-near.tick else selected+near.tick
                        } else {
                            if(pick !in selected) selected=setOf(pick ?: t)
                            offset=t-(pick ?: t)
                        }
                    }
                    if(!multi && c.pressed && (pick==null || c.previousPressed && c.position!=c.previousPosition)) {
                        val moving=original.points.filter { it.tick in selected && pick!=null }
                        val add=if(moving.isEmpty()) listOf(Knot(t,v,curve)) else {
                            val dt=t-offset-pick!!
                            val dv=v-moving.first { it.tick==pick }.value
                            original.shiftPoints(selected,dt,dv,range)
                        }
                        val kept=original.points-moving.toSet()
                        blocked=add==null || kept.size+add.size>POINT_CAP ||
                            (moving.isEmpty() && kept.any { it.tick==t })
                        if(!blocked && add!=null) {
                            draft=original.copy(points=kept).replace(1,0,add)
                            moved=add.map { it.tick }.toSet()
                        } else {
                            draft=null
                            moved=emptySet()
                        }
                    }
                    c.consume()
                } while(e.changes.any { it.pressed })
                if(blocked) library.message="Point already occupied or lane full"
                if(moved.isNotEmpty()) {
                    draft?.let { next ->
                        selected=moved
                        commit(next)
                    }
                    draft=null
                }
            }
        }) {
        fun x(t:Int)=(t-left).toFloat()/span*size.width
        fun y(v:Int)=(range.last-v).toFloat()/(range.last-range.first)*(size.height-20)+10
        for(i in 0..span/PPQ) drawLine(Color.White.copy(if(i%project.beats==0) .18f else .06f),
            Offset(x(left+i*PPQ),0f),Offset(x(left+i*PPQ),size.height))
        for(i in 1..3) drawLine(Color.White.copy(.08f),Offset(0f,size.height*i/4),Offset(size.width,size.height*i/4))
        var last=Offset(0f,y(lane.at(left,control.base)))
        for(i in 1..512) {
            val pos=Offset(size.width*i/512,y(lane.at(left+span*i/512,control.base)))
            drawLine(Mint,last,pos,2.dp.toPx())
            last=pos
        }
        for(point in lane.points) if(point.tick in left..left+span) {
            val pos=Offset(x(point.tick).coerceIn(9f,size.width-9f),y(point.value))
            drawCircle(if(point.tick in selected) Color(0xFFFFAD76) else Mint,6.dp.toPx(),pos)
            drawCircle(Ink,2.dp.toPx(),pos)
        }
        if(open) drawLine(Color.White,Offset(x(tick),0f),Offset(x(tick),size.height),3f)
    }
    if(open) {
        Slider(value.toFloat(),{capture(it.roundToInt())},Modifier.semantics { contentDescription="Automation fader" },
            enabled=control.id!=TEMPO_LANE && !paused && mode!=Ride.Read && !full,valueRange=range.first.toFloat()..range.last.toFloat(),
            onValueChangeFinished={capture(release=true)})
    } else {
        Tools {
            Tool("‹",left>0) { start=max(0,left-span) }
            Tool("›",left+span<MAX_TICK) { start+=span }
            Tool("${span/(project.beats*PPQ)} bars") {
                span=if(span>=8*project.beats*PPQ) project.beats*PPQ else span*2
            }
            Tool(if(grid==1) "Free" else "Snap 1/${4*PPQ/grid}") {
                grid=when(grid) { STEP->120;120->1;1->PPQ;else->STEP }
            }
            Tool(curve.name) {
                curve=Curve.entries[(curve.ordinal+1)%4]
                if(marked.isNotEmpty()) commit(lane.replace(1,0,marked.map { it.copy(curve=curve) }))
            }
            Tool(if(multi) "✓ Select" else "Select") { multi=!multi }
            Tool("All") { selected=lane.points.map { it.tick }.toSet() }
        }
        fun paste(points:List<Knot>,at:Int) {
            if(lane.points.size+points.size>POINT_CAP || at+points.last().tick-points.first().tick>MAX_TICK) {
                library.message="Selection exceeds the lane limit"; return
            }
            val add=points.map { it.copy(tick=at+it.tick-points.first().tick) }
            commit(lane.replace(1,0,add))
            selected=add.map { it.tick }.toSet()
        }
        Tools {
            Tool("Delete",marked.isNotEmpty()) { commit(lane.copy(points=lane.points-marked.toSet())); selected=emptySet() }
            Tool("Copy",marked.isNotEmpty()) { clipboard=marked }
            Tool("Paste",clipboard.isNotEmpty()) { paste(clipboard,left) }
            Tool("Duplicate",marked.isNotEmpty()) { paste(marked,marked.last().tick+grid) }
            Tool("Undo",library.canUndo) { library.history(true) }
            Tool("Redo",library.canRedo) { library.history(false) }
        }
        if(marked.isNotEmpty()) Tools {
            Text("${marked.size} selected",color=Mint)
            fun nudge(dt:Int,dv:Int) {
                val shifted=lane.shiftPoints(selected,dt,dv,range)
                if(shifted==null) library.message="Point already occupied"
                else {
                    commit(lane.copy(points=lane.points-marked.toSet()).replace(1,0,shifted))
                    selected=shifted.map { it.tick }.toSet()
                }
            }
            Tool("−1") { nudge(0,-1) }
            Tool("+1") { nudge(0,1) }
            Tool("Earlier") { nudge(-grid,0) }
            Tool("Later") { nudge(grid,0) }
            LaneEdit.entries.forEach { edit ->
                Tool(edit.label,marked.size>1) { commit(lane.reshape(selected,edit,range)) }
            }
        }
        Text("Tap to add, drag to move. Select several points, then leave Select to drag them together. Paste starts at the left edge.")
        Text("Choose a recording mode before Play. Stop commits one undoable pass.")
    }
}
