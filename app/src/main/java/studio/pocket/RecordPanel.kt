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
import androidx.compose.runtime.saveable.rememberSaveable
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
    var device by rememberSaveable { mutableIntStateOf(0) }
    var channels by rememberSaveable { mutableIntStateOf(1) }
    var count by rememberSaveable { mutableIntStateOf(1) }
    var start by rememberSaveable { mutableIntStateOf(0) }
    var bars by rememberSaveable { mutableIntStateOf(0) }
    var passes by rememberSaveable { mutableIntStateOf(1) }
    var latency by rememberSaveable { mutableIntStateOf(0) }
    var monitor by rememberSaveable { mutableIntStateOf(0) }
    var tune by rememberSaveable { mutableStateOf(false) }
    var root by rememberSaveable { mutableIntStateOf(0) }
    var scale by rememberSaveable { mutableStateOf("Chromatic") }
    var strength by rememberSaveable { mutableIntStateOf(90) }
    var speed by rememberSaveable { mutableIntStateOf(70) }
    var wet by rememberSaveable { mutableIntStateOf(100) }
    val row=library.arm
    val track=song.tracks.getOrNull(row)
    val plan=TakePlan(p.bpm,p.beats,channels,count,start,bars,if(bars==0) 1 else passes,latency)
    val mask=(0..11).filter { inScale(it,root,scales.getValue(scale)) }.sumOf { 1 shl it }
    val options=RecordOptions(if(track==null) song.tracks.size else row,plan,device,monitor,if(tune) Insert(40,strength,speed,wet).packet() else 0L,mask)
    var settings by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(library.recording) { if(library.recording!=null) settings=false }
    var presets by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<RecordOptions?>(null) }
    val request=rememberLauncherForActivityResult(RequestPermission()) { granted ->
        if(granted) pending?.let(library::record) ?: run { library.message="Microphone enabled. Tap Record again." }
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
            Text(track?.name ?: "New vocal track",fontSize=22.sp,fontWeight=FontWeight.Bold)
            Text("${if(channels==1) "Mono" else "Stereo"} · Bar ${start+1} · ${count} bar count-in · ${latency} ms",color=Mint)
            if (bars>0 || monitor>0) {
                Text(buildList {
                    if (bars>0) add("$bars bars × $passes passes")
                    if (monitor>0) add("Monitor $monitor%")
                }.joinToString(" · "),color=Mist)
            }
            Button({
                if(context.checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED)
                    library.record(options)
                else { pending=options; request.launch(Manifest.permission.RECORD_AUDIO) }
            },modifier=Modifier.fillMaxWidth().heightIn(min=56.dp),
                enabled=(track!=null || song.tracks.size<64) && !library.busy && pending==null,
                colors=ButtonDefaults.buttonColors(containerColor=Color(0xFFFF647C),contentColor=Color.Black)) {
                Text(if(track==null) "Record new vocal" else "Start recording",fontWeight=FontWeight.Bold)
            }
            Text("Dry WAV · 48 kHz · 16-bit. Stay in the app and use headphones.",fontSize=13.sp)
            if(track==null && song.tracks.size>=64) Text("Track limit reached. Choose a destination below.")
            Tools {
                Tool(if(settings) "Hide settings" else "Recording settings") { settings=!settings }
                if(track!=null) Tool("Vocal FX") { presets=true }
                Tool(if(tune) "Pitch guide on" else "Pitch guide off") { tune=!tune }
                if(track!=null) Tool("New destination") { library.arm=-1 }
            }
            Tools {
                Tool("+ Vocal track",song.tracks.size<64) {
                    library.arrange(song.recordDestination(song.tracks.size))
                    library.arm=song.tracks.size
                }
                song.tracks.forEachIndexed { i,t ->
                    Tool(if(i==row) "● ${t.name}" else t.name) { library.arm=i }
                }
            }
        }
        if(presets && track!=null) Editor("Vocal FX",{presets=false}) {
            val free=8-song.strip(row).effects.inserts.size
            Text("Add two playback effects to ${track.name}. Dry takes stay unchanged.")
            if(free<2) Text("Free two slots in Mixer → Channels → Inserts.")
            VocalPreset.entries.forEach { preset ->
                Tool(preset.title,free>=2) {
                    library.arrange(song.addVocalPreset(row,preset))
                    presets=false
                }
                Text(preset.chain.joinToString(" → ") { it.type.name },color=Mist)
            }
        }
        if(track!=null && song.strip(row).effects.inserts.isNotEmpty()) Tools {
            Text("${song.strip(row).effects.inserts.size} inserts · ${track.name}",color=Mint)
            Tool("Undo edit",library.canUndo) { library.history(true) }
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
        if(!settings && track!=null && track.clips.any { it.takeGroup!=0L }) Block {
            Label("TAKES · NEWEST FIRST")
            track.clips.indices.filter { track.clips[it].takeGroup!=0L }.groupBy {
                track.clips[it].let { c -> c.takeGroup to c.start }
            }.entries.sortedByDescending { it.key.first }.forEach { (key,indices) ->
                if(indices.size>1) Tools {
                    val current=indices.indexOfFirst { !track.clips[it].muted }
                    Tool("Next take") {
                        val next=indices[(current+1)%indices.size]
                        library.arrange(song.replace(row,track.chooseTake(next)))
                    }
                    Text("Bar ${key.second/(p.beats*4)+1} · ${indices.size} takes")
                }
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
            Text("Return to Studio for playback. Split a multi-take group to choose each section separately.")
        }
        if(!settings) return@Column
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
            Tools {
                Tool("−1 ms",latency>0) { latency-- }
                Tool("+1 ms",latency<500) { latency++ }
                Tool("Reset timing",latency!=0) { latency=0 }
            }
            Text("For late recordings, increase this by the measured delay. It trims the start of new takes. Existing clips stay in place.")
        }
        Block {
            Label("HEADPHONE MONITOR")
            Text("Use a wired headset or USB headphone output. Start low to avoid feedback. Processing affects monitoring only.")
            RecordSlider("Monitor level",monitor) { monitor=it }
            Tool(if(tune) "Disable pitch guide" else "Enable pitch guide") { tune=!tune }
            if(tune) {
                Text(if(monitor==0) "Visual guide only. Raise the monitor level for headphone correction."
                    else "Pitch correction applies only to the headphone mix. The take stays dry.")
                Tools {
                    Tool("Key · ${pitchNames[root]}") { root=(root+1)%12 }
                    scales.keys.forEach { s -> Tool(if(s==scale) "✓ $s" else s) { scale=s } }
                }
                Tools {
                    VocalTuning.entries.forEach { preset ->
                        val active = strength==preset.strength && speed==preset.speed && wet==preset.wet
                        Tool(if(active) "✓ ${preset.label}" else preset.label) {
                            strength=preset.strength
                            speed=preset.speed
                            wet=preset.wet
                        }
                    }
                }
                RecordSlider("Strength",strength) { strength=it }
                RecordSlider("Speed",speed) { speed=it }
                RecordSlider("Wet",wet) { wet=it }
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
    var right by remember { mutableIntStateOf(0) }
    var highest by remember { mutableIntStateOf(0) }
    var hz by remember { mutableFloatStateOf(0f) }
    var status by remember { mutableStateOf("") }
    var warning by remember { mutableStateOf("") }
    LaunchedEffect(session) {
        while(true) {
            frame=session.elapsed
            level=session.peak
            right=session.rightPeak
            highest=session.highest
            hz=session.hz
            status=session.status
            warning=session.warning
            delay(65)
        }
    }
    val plan=session.plan
    AlertDialog(onDismissRequest={},title={ Text(status) },text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            val pos=(frame-plan.first).coerceAtLeast(0)
            val pass=if(plan.length==0L) 1 else minOf(plan.passes,1+(pos/plan.length).toInt())
            if(frame<plan.first) Text("Capture in %.1f s".format((plan.first-frame)/48000.0))
            else Text("%02d:%02d   ·   Pass %d / %d".format(pos/2880000,pos/48000%60,pass,plan.passes),
                fontWeight=FontWeight.Bold,fontSize=21.sp)
            InputMeter(if(plan.channels==1) "Input" else "Left",level)
            if(plan.channels==2) InputMeter("Right",right)
            Text(when {
                highest>=32767 -> "Full scale reached · reduce input gain"
                highest==0 -> "No input signal"
                else -> "Peak %.1f dBFS".format(20*log10(highest/32768.0))
            },color=if(highest>=32767) MaterialTheme.colorScheme.error else Mist)
            if(session.options.tuning != 0L) {
                val pitch = vocalPitch(hz,session.options.scale)
                if(pitch==null) Text("Pitch guide · sing a steady note",color=Mist)
                else {
                    val error = pitch.cents
                    val cue = when {
                        abs(error)<=5 -> "On target"
                        error<0 -> "${-error} cents flat"
                        else -> "$error cents sharp"
                    }
                    Text("Input · ${pitchLabel(pitch.input)}   ${hz.roundToInt()} Hz")
                    Text("Target · ${pitchLabel(pitch.target)}   $cue",color=Mint)
                    BoxWithConstraints(Modifier.fillMaxWidth().height(20.dp)) {
                        val span = maxWidth - 10.dp
                        Box(Modifier.offset(y=9.dp).fillMaxWidth().height(2.dp).background(Mist))
                        Box(Modifier.offset(x=span/2+4.dp).width(2.dp).fillMaxHeight().background(Mist))
                        Box(Modifier.offset(x=span*((error.coerceIn(-100,100)+100)/200f),y=3.dp)
                            .size(10.dp,14.dp).background(Mint))
                    }
                }
            }
            if(warning.isNotBlank()) Text(warning)
        }
    },confirmButton={ Button({ session.stopping=true }) { Text("Stop & save") } })
}

@Composable
private fun InputMeter(name:String,level:Int) {
    val db=20*log10(max(.00001f,level/32768f))
    Text(if(level==0) "$name · silent" else "$name · %.1f dBFS".format(db))
    LinearProgressIndicator(progress={ ((db+60)/60).coerceIn(0f,1f) },
        color=when { db>=-1 -> MaterialTheme.colorScheme.error; db>=-6 -> colors[2]; else -> Mint },
        modifier=Modifier.fillMaxWidth().height(12.dp))
}
