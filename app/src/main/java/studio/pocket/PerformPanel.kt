package studio.pocket

import android.graphics.Paint
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import kotlinx.coroutines.delay

@Composable
private fun Choice(title:String, values:Collection<String>, select:(String)->Unit) {
    var menu by remember { mutableStateOf(false) }
    Box {
        Tool(title) { menu=true }
        DropdownMenu(menu,{menu=false}) {
            values.forEach { value ->
                DropdownMenuItem({Text(value)},{menu=false; select(value)})
            }
        }
    }
}

@Composable
fun PerformPanel(library:Library,p:Performance,outputRate:Int,start:()->Unit,stop:()->Unit) = with(p) {
    val context=LocalContext.current
    val ports=remember { MidiPorts(context,p) }
    DisposableEffect(ports) { ports.start(); onDispose { ports.dispose() } }
    LaunchedEffect(outputRate) {
        p.rate=outputRate
        if(rate>0) status="Ready · ${rate/1000f} kHz"
        if(rate<0) status="Audio unavailable"
        while(rate>0) {
            if(NativeEngine.info(11)==1) { stop(); status="WAV read failed. Check project media."; break }
            if(NativeEngine.info(0)<0) { stop(); status="Audio disconnected"; break }
            pump()
            delay(7)
        }
    }
    fun leave() { if(!library.busy) { stop(); library.performance=null } }
    BackHandler { leave() }
    val active=outputRate>0
    val idle=!active && !library.busy
    var size by remember { mutableIntStateOf(7) }
    var count by remember { mutableIntStateOf(16) }
    var bank by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement=Arrangement.spacedBy(8.dp)) {
        Tools {
            Tool("‹ Studio",!library.busy) { leave() }
            Text("Perform",fontSize=24.sp)
            Text(status,color=if(writing) Color(0xFFFF8A85) else Mint)
        }
        Tools {
            Tool(if(active) "Stop audio" else "Enable audio",!library.busy) {
                if(active) stop() else {
                    NativeEngine.configure(library.current.beats,if(click) 65 else 0)
                    start()
                }
            }
            Tool(if(writing) "Finish take" else "Record notes",active) { if(writing) finish() else record() }
            Tool("Panic",active) { panic() }
            Tool(if(backing) "With song" else "Solo",idle) { backing=!backing }
            Tool(if(click) "Click on" else "Click off") {
                click=!click
                NativeEngine.configure(library.current.beats,if(click) 65 else 0)
            }
            Tool(if(snap) "Quantized" else "Free timing",!writing) { snap=!snap }
        }
        Tools {
            Tool(if(pads) "Keyboard" else "Drum pads",idle) {
                bank=0
                pads=!pads
                sound=if(pads) "Volt banks" else "Copper lead"
                style="Together"
            }
            if(pads && idle) Tool("Next kit") {
                bank=0
                sound=kits[(kits.indexOf(sound)+1)%kits.size]
            }
            if(idle) Choice(sound,sounds.keys) { bank=0; sound=it } else Text(sound,color=Mint)
            if(pads) {
                val banks=if(patch.kind==Instrument.VOLT)
                    ((patch.zones.maxOf { it.high }-36)/count+1).coerceIn(1,64/count) else 64/count
                Tool("Bank ${bank+1}",banks>1) { panic(); bank=(bank+1)%banks }
                Tool(if(count==8) "2 × 4" else if(count==16) "4 × 4" else "8 × 8") {
                    panic(); bank=0; count=when(count) { 8->16; 16->64; else->8 }
                }
            } else {
                Tool("−",base>0) { base-=12 }
                Text(pitchLabel(base))
                Tool("+",base<96) { base+=12 }
                Tool("$size whites") { size=if(size==7) 14 else 7 }
                Tool(if(sustain) "Sustain on" else "Sustain off") { pedal(!sustain) }
            }
        }
        if(pads) Tools {
            Tool(if(touchVelocity) "Touch velocity" else "Fixed velocity") { touchVelocity=!touchVelocity }
            if(snap) Tool("Take swing ${padSwing}%",!writing) { padSwing=(padSwing+10)%60 }
            if(touchVelocity) Text("Top hits harder",color=Mint)
        }
        SurfaceKeys(p,size,count,bank,active)
        Tools {
            if(pads) {
                Tool(if(style=="Repeat") "Roll on" else "Roll off") {
                    panic()
                    style=if(style=="Repeat") "Together" else "Repeat"
                }
                listOf(8,16,32,64).forEach { division ->
                    val ticks=PPQ*4/division
                    Tool(if(interval==ticks) "✓ 1/$division" else "1/$division",!writing) {
                        panic()
                        interval=ticks
                    }
                }
            } else {
                Choice(style,listOf("Together","Strum","Arp")) { panic(); style=it }
                Tool("1/${PPQ*4/interval}",!writing) { interval=when(interval) { STEP->120;120->480;else->STEP } }
                Choice(shape,shapes.keys) { shape=it; inversion=0 }
                Choice(pitchNames[root],pitchNames) { root=pitchNames.indexOf(it) }
                Choice(scale,scales.keys) { scale=it }
                Tool(if(lock) "Locked" else "Scale lock") { lock=!lock }
                Tool("Inversion $inversion",shape!="Single") { inversion=(inversion+1)%shapes.getValue(shape).size }
                Tool(if(spread) "Open" else "Close",shape!="Single") { spread=!spread }
            }
        }
        Tools {
            Text("Velocity $velocity")
            Slider(velocity.toFloat(),{velocity=it.toInt()},Modifier.width(155.dp),valueRange=1f..127f)
            Text("Bend")
            Slider(bend.toFloat(),{expression(it.toInt(),mod)},Modifier.width(140.dp),
                valueRange=-8192f..8191f,onValueChangeFinished={expression(0,mod)})
            Text("Mod")
            Slider(mod.toFloat(),{expression(bend,it.toInt())},Modifier.width(140.dp),valueRange=0f..127f)
        }
        if(!pads) Tools {
            Tool(if(guide) "Snap roots on" else "Snap roots off") { guide=!guide }
            if(style=="Arp") {
                Choice(order.label,ArpOrder.entries.map { it.label }) { label ->
                    order=ArpOrder.entries.first { it.label==label }
                }
                Tool(if(octaves==1) "1 octave" else "$octaves octaves") { octaves=octaves%3+1 }
            }
            val held=sounding.values.map { it.key }.distinct().sorted()
            Text(if(held.isEmpty()) "Play to see notes" else held.joinToString(" · ") { pitchLabel(it) },color=Mint)
        }
        if(pads) Text("Hold a pad with Roll on to repeat. The selected rate also sets the recording grid. Swing applies when saving quantized takes.")
        Text("MIDI  ·  ${ports.label}",color=Mint)
        Tools {
            ports.devices.forEach { device -> device.ports.forEach { port ->
                Tool(portTitle(device,port)) { ports.connect(device,port) }
            } }
            Tool("Profile $profile") { nextProfile() }
            Tool("Disconnect") { ports.close() }
            Tool(if(channel==0) "Omni" else "Ch $channel") { panic(); channel=(channel+1)%17; saveMapping() }
            Tool(if(learning) "Move a CC…" else if(cc<0) "Learn velocity" else "Velocity CC $cc") { learning=!learning }
            if(cc>=0) Tool("Clear CC") { cc=-1; learning=false; saveMapping() }
            Tool("Shift $transpose") { panic(); transpose=if(transpose>=24) -24 else transpose+12; saveMapping() }
            Tool(if(clockSync) "MIDI clock" else "Local clock") { panic(); clockSync=!clockSync }
        }
        Text("Stop audio to change instruments. Open a saved take in Piano Roll to edit or export MIDI.")
    }
}

@Composable
private fun SurfaceKeys(p:Performance,whites:Int,count:Int,bank:Int,active:Boolean) = with(p) {
    val columns=if(count==64) 8 else 4
    val rows=count/columns
    val white=List(whites) { base+it/7*12+listOf(0,2,4,5,7,9,11)[it%7] }
    val blacks=(1 until whites).filter { white[it]-white[it-1]==2 }
    val label=if(pads) "Performance pads" else "Performance keys"
    val names=remember(sound,pads) {
        if(!pads || patch.kind!=Instrument.VOLT) emptyMap() else {
            val kit=patch
            (36..99).associateWith { k ->
                val zone=kit.zones.firstOrNull { k in it.low..it.high }
                when {
                    zone==null -> "—"
                    zone.sample.isNotEmpty() -> sampleNames[zone.sample] ?: "Missing"
                    else -> Voice.entries[(k-36)%8].label
                }
            }
        }
    }
    val paint=remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign=Paint.Align.CENTER } }
    Canvas(Modifier.fillMaxWidth().height(if(pads) (rows*62).dp else 212.dp)
        .semantics { contentDescription=label }
        .pointerInput(active,white,pads,count,bank,sound) {
            if(!active) return@pointerInput
            val down=mutableMapOf<Long,Int>()
            try {
                awaitEachGesture {
                    do {
                        val event=awaitPointerEvent()
                        for(change in event.changes) {
                            val id=change.id.value
                            val x=change.position.x/size.width
                            val y=change.position.y/size.height
                            val key=when {
                                !change.pressed || x<0 || x>=1 || y<0 || y>=1 -> null
                                pads -> 36+bank*count+(y*rows).toInt()*columns+(x*columns).toInt()
                                else -> blacks.find { y<.6f && kotlin.math.abs(x*whites-it)<.31f }
                                    ?.let { white[it]-1 } ?: white[(x*whites).toInt()]
                            }
                            if(key!=down[id]) {
                                lift(id); down.remove(id)
                                if(key!=null && names[key]!="—") {
                                    val v=if(pads && touchVelocity) padVelocity(velocity,(y*rows)%1f) else velocity
                                    press(id,key,v)
                                    down[id]=key
                                }
                            }
                            change.consume()
                        }
                    } while(event.changes.any { it.pressed })
                }
            } finally { down.keys.forEach(::lift) }
        }) {
        val playing=sounding.values.map { it.key }.toSet()
        fun key(k:Int,x:Float,y:Float,w:Float,h:Float,dark:Boolean=false) {
            val lit=k in playing
            val color=when {
                lit -> Mint
                names[k]=="—" -> Panel
                pads -> listOf(0xFF385571,0xFF554978,0xFF23615D,0xFF704453).let { Color(it[(k-36)/columns%4]) }
                dark -> Color(0xFF222633)
                else -> Color(0xFFE8EAF3)
            }
            drawRoundRect(color,Offset(x+2,y+2),Size(w-4,h-4),CornerRadius(9f))
            if(!pads && inScale(k,root,scales.getValue(scale)))
                drawCircle(if(k%12==root) Color(0xFFFF985B) else Color(0xFF36B997),5.dp.toPx(),Offset(x+w/2,y+h-38.dp.toPx()))
            paint.color=if((dark || pads) && !lit) android.graphics.Color.WHITE else android.graphics.Color.BLACK
            paint.textSize=minOf(14.sp.toPx(),w*.32f)
            val title=names[k]
            if(title!=null) {
                val fit=paint.breakText(title,true,w*.89f,null)
                drawContext.canvas.nativeCanvas.drawText(title.take(fit),x+w/2,y+h*.44f,paint)
                paint.textSize=minOf(11.sp.toPx(),w*.25f)
            }
            drawContext.canvas.nativeCanvas.drawText(pitchLabel(k),x+w/2,y+h*(if(title!=null) .78f else if(pads) .58f else .94f),paint)
        }
        if(pads) {
            val w=size.width/columns
            val h=size.height/rows
            repeat(count) { key(36+bank*count+it,it%columns*w,it/columns*h,w,h) }
        } else {
            val w=size.width/whites
            white.forEachIndexed { i,k -> key(k,i*w,0f,w,size.height) }
            blacks.forEach { key(white[it]-1,(it-.31f)*w,0f,.62f*w,size.height*.6f,true) }
        }
    }
}
