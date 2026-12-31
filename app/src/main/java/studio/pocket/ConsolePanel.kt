package studio.pocket

import androidx.compose.foundation.lazy.*
import android.content.Intent
import androidx.compose.ui.platform.LocalContext
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.*

internal fun SongLayout.channelName(id: Int) = if(id<GROUP) tracks[id].name else busNames[id-GROUP]

@Composable
internal fun ConsolePanel(library: Library,open: Boolean,exit: () -> Unit) {
    val context=LocalContext.current
    val song=library.current.arrangement
    var selected by rememberSaveable { mutableIntStateOf(0) }
    val id=if(selected<GROUP && selected !in song.tracks.indices) 0 else selected
    val strip=song.strip(id)
    var inserts by rememberSaveable { mutableStateOf(false) }
    var copied by remember { mutableStateOf<List<Insert>?>(null) }
    var saving by remember { mutableStateOf(false) }
    if(inserts) {
        EffectsPanel(library,open,id) { inserts=false }
        return
    }
    BackHandler(onBack=exit)
    fun update(s: Strip) = library.arrange(song.withStrip(id,s))
    val export=rememberLauncherForActivityResult(CreateDocument("audio/wav")) { uri ->
        if(uri!=null) library.renderTrack(id,uri)
    }
    Tools {
        Tool("‹ Mixer",click=exit)
        Text("Channels",fontWeight=FontWeight.Bold,fontSize=21.sp)
        Tool("Master") { selected=MASTER }
        Tool("Groups") { selected=GROUP }
        if (song.tracks.any { it.solo } || song.mixer.buses.any { it.solo }) {
            Tool("Clear solos") { library.arrange(song.soloOnly()) }
        }
        Tool("Returns") { selected=RETURN }
    }
    val ids=song.tracks.indices + (GROUP..MASTER)
    val bank = rememberLazyListState()
    LaunchedEffect(id, ids.size) {
        val index = ids.indexOf(id)
        if (bank.layoutInfo.visibleItemsInfo.none { it.index == index &&
                it.offset >= 0 && it.offset + it.size <= bank.layoutInfo.viewportEndOffset }) {
            bank.scrollToItem(index)
        }
    }
    LazyRow(Modifier.fillMaxWidth(), state = bank, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(ids, key = { it }) { i ->
            val color=colors[if(i<GROUP) song.tracks[i].color else i-GROUP]
            val s=song.strip(i)
            Column(Modifier.width(124.dp).semantics { this.selected = id == i }.background(if(id==i) androidx.compose.ui.graphics.lerp(Panel,color,.14f) else Panel,RoundedCornerShape(12.dp))
                .border(if(id==i) 2.dp else 0.dp,if(id==i) color else Panel,RoundedCornerShape(12.dp))
                .clickable { selected=i }.padding(10.dp), verticalArrangement=Arrangement.spacedBy(6.dp)) {
                Text(song.channelName(i),color=color,maxLines=1,fontWeight=FontWeight.Bold)
                Peak(i,open,color)
                Text(if(s.mute) "Muted" else "${s.gain}%  ${if(s.solo) "Solo" else ""}")
                Text("${s.effects.inserts.size} FX",fontSize=12.sp)
            }
        }
    }
    key(id) {
        val track=song.tracks.getOrNull(id)
        Tools {
            Text(song.channelName(id),fontWeight=FontWeight.Bold,fontSize=19.sp)
            Tool(if(strip.mute) "Unmute" else "Mute") { update(strip.copy(mute=!strip.mute)) }
            if(id!=MASTER) Tool(if(strip.solo) "Unsolo" else "Solo") { update(strip.copy(solo=!strip.solo)) }
            Tool("Inserts") { inserts=true }
            if (id != MASTER) Tool("Solo only") { library.arrange(song.soloOnly(id)) }
            if(track!=null) Tool(if(library.arm==id) "Disarm" else "Arm",!open) {
                library.arm=if(library.arm==id) -1 else id
            }
        }
        Block {
            Fader("Volume",strip.gain,0..150,100) { update(strip.copy(gain=it)) }
            Fader("Pan",strip.pan,-100..100) { update(strip.copy(pan=it)) }
            Fader("Width",strip.width,0..200,100) { update(strip.copy(width=it)) }
            Text("Tap a value to reset it.",fontSize=12.sp,color=Mist)
        }
        if(id<GROUP) Tools {
            Text("Output")
            for(bus in listOf(MASTER,64,65,66,67)) {
                Tool((if(bus==strip.output) "✓ " else "")+song.channelName(bus),!open) { update(strip.copy(output=bus)) }
            }
        }
        if(id<RETURN) Block {
            Tool(if(strip.pre) "Pre-fader" else "Post-fader") { update(strip.copy(pre=!strip.pre)) }
            Fader("Send A",strip.sendA,0..100) { update(strip.copy(sendA=it)) }
            Fader("Send B",strip.sendB,0..100) { update(strip.copy(sendB=it)) }
        }
        Tools {
            Text("Sidechain key")
            for(source in listOf(RACK_BUS)+song.tracks.indices)
                Tool((if(strip.key==source) "✓ " else "")+song.channelName(source),!open) { update(strip.copy(key=source)) }
        }
        if(!open && (id<GROUP || id==RACK_BUS)) {
            Text("Measured source latency · frames. Other sources are delayed to match.")
            Fader("Latency",strip.latency,0..4096) { update(strip.copy(latency=it)) }
        }
        if(open) Text("Stop playback to change routing or render a track.")
        else {
            Tools {
                Tool("Copy inserts") { copied=strip.effects.inserts }
                Tool("Paste inserts",copied!=null) {
                    update(strip.copy(effects=strip.effects.copy(inserts=requireNotNull(copied))))
                }
                Tool("Save strip",song.mixer.presets.size<64) { saving=true }
            }
            if(saving) Editor("Mixer preset",{ saving=false }) {
                var name by remember { mutableStateOf("") }
                OutlinedTextField(name,{name=it.take(40)},label={Text("Preset name")})
                Tool("Save",name.isNotBlank() && name.trim() !in song.mixer.presets) {
                    val preset=strip.copy(effects=Effects(strip.effects.inserts))
                    library.arrange(song.copy(mixer=song.mixer.copy(presets=song.mixer.presets+(name.trim() to preset))))
                    saving=false
                }
            }
            if(song.mixer.presets.isNotEmpty()) Tools {
                song.mixer.presets.forEach { (name,s) ->
                    Tool(name) {
                        update(s.copy(output=if(id<GROUP) s.output else MASTER,
                            sendA=if(id<RETURN) s.sendA else 0,sendB=if(id<RETURN) s.sendB else 0,
                            solo=id!=MASTER && s.solo,effects=s.effects.copy(presets=strip.effects.presets)))
                    }
                    Tool("Delete $name") {
                        library.arrange(song.copy(mixer=song.mixer.copy(presets=song.mixer.presets-name)))
                    }
                }
            }
            if(track!=null) {
                Text("Dry WAV · 48 kHz stereo · before inserts, sends and fader")
                Tools {
                    if(track.frozen.isEmpty()) Tool("Freeze",track.clips.isNotEmpty()) { library.renderTrack(id,null) }
                    else Tool("Unfreeze") { library.arrange(song.replace(id,track.copy(frozen=""))) }
                    Tool("Share dry WAV",track.clips.isNotEmpty() && !open) {
                        library.shareTrack(id) { uri ->
                            val intent=Intent(Intent.ACTION_SEND).setType("audio/wav")
                                .putExtra(Intent.EXTRA_STREAM,uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            intent.clipData=android.content.ClipData.newRawUri("Track",uri)
                            runCatching { context.startActivity(Intent.createChooser(intent,"Share dry WAV")) }
                                .onFailure { library.message="No app available to share WAV." }
                        }
                    }
                    Tool("Export track",track.clips.isNotEmpty()) { export.launch(track.name+".wav") }
                }
            }
        }
    }
}

@Composable
internal fun Fader(label: String,value: Int,range: IntRange,reset: Int=0,change: (Int)->Unit) {
    val display = when(label) {
        "Pan" -> if(value==0) "Center" else "${if(value<0) "L" else "R"} ${abs(value)}"
        "Latency" -> "$value smp"
        else -> "$value%"
    }
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        Text(label,Modifier.widthIn(min=64.dp),fontWeight=FontWeight.Medium)
        Slider(value.toFloat(),{ val v=it.roundToInt(); if(v!=value) change(v) },
            Modifier.weight(1f).heightIn(min=52.dp).semantics {
                contentDescription = "$label fader"
                stateDescription = display
            },valueRange=range.first.toFloat()..range.last.toFloat(),
            colors=SliderDefaults.colors(thumbColor=Mint,activeTrackColor=Mint,inactiveTrackColor=Mist.copy(.24f)))
        TextButton({ change(reset) },Modifier.widthIn(min=76.dp).heightIn(min=48.dp).semantics {
            contentDescription = "$label $display. Reset to $reset"
        },enabled=value!=reset,contentPadding=PaddingValues(4.dp),
            colors=ButtonDefaults.textButtonColors(contentColor=Mint,disabledContentColor=Mist)) {
            Text(display,fontWeight=FontWeight.Bold)
        }
    }
}

@Composable
private fun Peak(id: Int,open: Boolean,tint: Color) {
    var peak by remember(id,open) { mutableFloatStateOf(0f) }
    LaunchedEffect(id,open) {
        if (open) NativeEngine.meter(id) // Discard peaks accumulated while off screen.
        while(open) {
            peak=max(peak*.72f,NativeEngine.meter(id)/10000f)
            delay(75)
        }
    }
    val db=20*log10(max(.0001f,peak))
    LinearProgressIndicator(progress={ ((db+60)/60).coerceIn(0f,1f) },
        color=if(db>=0) Color.Red else tint, modifier=Modifier.fillMaxWidth().height(7.dp))
    Text(if(db<=-60) "−∞ dB" else "${db.roundToInt()} dB",fontSize=12.sp)
}
