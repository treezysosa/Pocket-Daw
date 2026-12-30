package studio.pocket

import android.Manifest
import android.content.pm.PackageManager
import android.media.AudioManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.*

@Composable
internal fun RecordPanel(library: Library,exit: () -> Unit) {
    BackHandler(onBack=exit)
    val context=LocalContext.current
    val p=library.current
    val song=p.arrangement
    val audio=context.getSystemService(AudioManager::class.java)
    var devices by remember { mutableStateOf(audio.inputs()) }
    var device by remember { mutableIntStateOf(0) }
    var channels by remember { mutableIntStateOf(1) }
    var count by remember { mutableIntStateOf(1) }
    var start by remember { mutableIntStateOf(0) }
    var bars by remember { mutableIntStateOf(0) }
    var passes by remember { mutableIntStateOf(1) }
    var latency by remember { mutableIntStateOf(0) }
    var monitor by remember { mutableIntStateOf(0) }
    var tune by remember { mutableStateOf(false) }
    var root by remember { mutableIntStateOf(0) }
    var scale by remember { mutableStateOf("Chromatic") }
    var strength by remember { mutableIntStateOf(90) }
    var speed by remember { mutableIntStateOf(70) }
    var wet by remember { mutableIntStateOf(100) }
    val row=library.arm
    val track=song.tracks.getOrNull(row)
    val plan=TakePlan(p.bpm,p.beats,channels,count,start,bars,if(bars==0) 1 else passes,latency)
    val mask=(0..11).filter { inScale(it,root,scales.getValue(scale)) }.sumOf { 1 shl it }
    val options=RecordOptions(row,plan,device,monitor,if(tune) Insert(40,strength,speed,wet).packet() else 0L,mask)
    var pending by remember { mutableStateOf<RecordOptions?>(null) }
    val request=rememberLauncherForActivityResult(RequestPermission()) { granted ->
        if(granted) pending?.let(library::record)
        else library.message="Microphone access denied. Enable it in Android app permissions to record."
        pending=null
    }
    Column(Modifier.safeDrawingPadding().fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement=Arrangement.spacedBy(12.dp)) {
        Tools {
            Tool("‹ Studio",click=exit)
            Text("Recording",fontWeight=FontWeight.Bold,fontSize=24.sp)
            Text("${p.bpm} BPM",color=Mint)
        }
        Block {
            Label("DESTINATION")
            Tools {
                Tool("+ Vocal track",song.tracks.size<64) {
                    val n=song.tracks.size
                    library.arrange(song.copy(tracks=song.tracks+Track("Vocal ${n+1}",n%8)))
                    library.arm=n
                }
                song.tracks.forEachIndexed { i,t ->
                    Tool(if(i==row) "● ${t.name}" else t.name) { library.arm=i }
                }
            }
            Text(if(track==null) "Arm a track above or in Mixer → Channels." else "Armed · ${track.name}",color=Mint)
            Button({
                if(context.checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED)
                    library.record(options)
                else { pending=options; request.launch(Manifest.permission.RECORD_AUDIO) }
            },enabled=track!=null && !library.busy, colors=ButtonDefaults.buttonColors(
                containerColor=Color(0xFFFF647C),contentColor=Color.Black)) { Text("Start recording") }
            Text("Dry WAV · 48 kHz · 16-bit. Recording stops when you leave the app.")
        }
        val pendingTakes by produceState<List<PendingAudio>>(emptyList(),library.busy) {
            value=if(library.busy) emptyList() else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                pendingAudio(context.filesDir)
            }
        }
        pendingTakes.forEach { source ->
            Block {
                Text("Unsaved takes · ${java.util.Date(source.folder.lastModified())}")
                Text("Recover to the armed track at bar ${source.startBar+1}.")
                Tool("Recover",track!=null) { library.recoverTake(source,row) }
            }
        }
        if(track!=null && track.clips.any { it.takeGroup!=0L }) Block {
            Label("TAKES · SELECT TO KEEP")
            track.clips.indices.filter { track.clips[it].takeGroup!=0L }.groupBy {
                track.clips[it].let { c -> c.takeGroup to c.start }
            }.forEach { (key,indices) ->
                Tools {
                    Text("Step ${key.second+1}")
                    indices.forEachIndexed { i,index ->
                        val clip=track.clips[index]
                        Tool(if(clip.muted) "Take ${i+1}" else "✓ Take ${i+1}") {
                            library.arrange(song.replace(row,track.chooseTake(index)))
                        }
                    }
                    if(indices.size>1 && indices.all { track.clips[it].length>1 }) {
                        val length=indices.minOf { track.clips[it].length }
                        Tool("Split takes",song.tracks.sumOf { it.clips.size }+indices.size<=2048) {
                            val clips=track.clips.flatMapIndexed { i,c ->
                                if(i in indices) c.split(c.start+length/2) else listOf(c)
                            }
                            library.arrange(song.replace(row,track.copy(clips=clips,frozen="")))
                        }
                    }
                }
            }
            Text("Split a group in half to choose different takes for each section. Return to Studio for playback.")
        }
        Block {
            Label("INPUT")
            Tools {
                Tool("Refresh") { devices=audio.inputs(); device=0 }
                Tool(if(device==0) "✓ System default" else "System default") { device=0 }
                devices.forEach { input ->
                    Tool((if(input.id==device) "✓ " else "")+"${input.productName} · ${input.id}") { device=input.id }
                }
            }
            Tools {
                Tool(if(channels==1) "✓ Mono" else "Mono") { channels=1 }
                Tool(if(channels==2) "✓ Stereo" else "Stereo") { channels=2 }
                Tool(if(p.mute) "Click off" else "Click on") { library.edit(p.copy(mute=!p.mute)) }
            }
            Text("Use headphones to keep the backing track out of the microphone.")
        }
        Block {
            Label("PUNCH & LOOP")
            Tools {
                Text("Count-in")
                (0..2).forEach { n -> Tool(if(n==count) "✓ $n bars" else "$n bars") { count=n } }
            }
            Stepper("Start bar",start+1,1..256) { start=it-1 }
            Stepper("Bars · 0 until stopped",bars,0..128) { bars=it }
            if(bars>0) Stepper("Passes",passes,1..8) { passes=it }
            Text("Playback starts at bar 1. Only the selected range is saved. Extra passes repeat that range.")
            RecordSlider("Input compensation · ms",latency,500) { latency=it }
        }
        Block {
            Label("HEADPHONE MONITOR")
            Text("Use a wired headset or USB headphone output. Start low to avoid feedback. Processing affects monitoring only.")
            RecordSlider("Monitor level",monitor) { monitor=it }
            if(monitor>0) {
                Tool(if(tune) "Pitch correction on" else "Pitch correction off") { tune=!tune }
                if(tune) {
                    Tools {
                        Tool("Key · ${pitchNames[root]}") { root=(root+1)%12 }
                        scales.keys.forEach { s -> Tool(if(s==scale) "✓ $s" else s) { scale=s } }
                    }
                    RecordSlider("Strength",strength) { strength=it }
                    RecordSlider("Speed",speed) { speed=it }
                    RecordSlider("Wet",wet) { wet=it }
                }
            }
        }
    }
}

@Composable
private fun Stepper(label: String,value: Int,range: IntRange,set: (Int)->Unit) {
    Tools {
        Tool("−",value>range.first) { set(value-1) }
        Text("$label   $value")
        Tool("+",value<range.last) { set(value+1) }
    }
}

@Composable
private fun RecordSlider(label: String,value: Int,max: Int=100,set: (Int)->Unit) {
    Text("$label   $value")
    Slider(value.toFloat(),{set(it.roundToInt())},valueRange=0f..max.toFloat())
}

@Composable
internal fun RecordingProgress(session: RecordingSession) {
    var frame by remember { mutableLongStateOf(0L) }
    var level by remember { mutableIntStateOf(0) }
    var hz by remember { mutableFloatStateOf(0f) }
    var status by remember { mutableStateOf("") }
    var warning by remember { mutableStateOf("") }
    LaunchedEffect(session) {
        while(true) {
            frame=session.elapsed
            level=session.peak
            hz=session.hz
            status=session.status
            warning=session.warning
            delay(65)
        }
    }
    val plan=session.options.plan
    AlertDialog(onDismissRequest={},title={ Text(status) },text={
        Column(verticalArrangement=Arrangement.spacedBy(10.dp)) {
            val pos=(frame-plan.first).coerceAtLeast(0)
            val pass=if(plan.length==0L) 1 else minOf(plan.passes,1+(pos/plan.length).toInt())
            val db=20*log10(max(.0001f,level/32768f))
            Text("Pass $pass / ${plan.passes}    ·    ${pos/48000} s")
            LinearProgressIndicator(progress={ ((db+60)/60).coerceIn(0f,1f) },
                color=if(db> -1) Color.Red else Mint,modifier=Modifier.fillMaxWidth())
            Text(if(level==0) "No input level" else "${db.roundToInt()} dBFS")
            if(hz>0) {
                val note=(69+12*log2(hz/440f)).roundToInt().coerceIn(0,127)
                Text("Input · ${pitchLabel(note)}   ${hz.roundToInt()} Hz",color=Mint)
            }
            if(warning.isNotBlank()) Text(warning)
        }
    },confirmButton={ Button({ session.stopping=true }) { Text("Stop & save") } })
}
