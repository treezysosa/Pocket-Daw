package studio.pocket

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.*

data class WaveState(val buffer: AudioBuffer,val analysis: SampleMap)

class WaveSession(val title: String,val row: Int,val clip: Int,initial: WaveState) {
    internal val player=Audition()
    var current by mutableStateOf(initial)
        private set
    val past=mutableStateListOf<WaveState>()
    val future=mutableStateListOf<WaveState>()
    var clipboard by mutableStateOf<AudioBuffer?>(null)
    fun commit(next: WaveState) {
        past.add(current)
        while(past.size>12 || past.sumOf { it.buffer.data.size }>8*1024*1024) past.removeAt(0)
        future.clear()
        current=next
    }
    fun undo(back: Boolean) {
        val from=if(back) past else future
        if(from.isEmpty()) return
        (if(back) future else past).add(current)
        current=from.removeAt(from.lastIndex)
    }
}

@Composable
internal fun SampleEditor(library: Library,session: WaveSession) {
    val pcm=session.current.buffer
    val info=session.current.analysis
    val n=pcm.frames
    val bpm=library.current.bpm
    val player=session.player
    var start by remember(pcm) { mutableIntStateOf(0) }
    var end by remember(pcm) { mutableIntStateOf(n) }
    var boost by remember { mutableIntStateOf(1) }
    var zoom by remember(pcm) { mutableIntStateOf(1) }
    var scroll by remember(pcm) { mutableIntStateOf(0) }
    var moveEnd by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf("") }
    var tab by remember { mutableIntStateOf(0) }
    var gain by remember { mutableIntStateOf(-3) }
    var mode by remember { mutableIntStateOf(0) }
    var pitch by remember { mutableIntStateOf(0) }
    var duration by remember { mutableIntStateOf(100) }
    var sourceBpm by remember(pcm) { mutableIntStateOf(info.bpm ?: bpm) }
    var listen by remember { mutableStateOf(false) }
    var cuts by remember(pcm) { mutableStateOf(listOf<Int>()) }
    val cutHistory=remember(pcm) { mutableStateListOf<List<Int>>() }
    fun setBoundaries(next: List<Int>, record: Boolean=true) {
        if(next==cuts) return
        player.close()
        if(record) {
            if(cutHistory.size==32) cutHistory.removeAt(0)
            cutHistory.add(cuts)
        }
        val old=listOf(0)+cuts+n
        val a=old.indexOf(start)
        val b=old.indexOf(end)
        if(next.size==cuts.size && a>=0 && b>a) {
            val edges=listOf(0)+next+n
            start=edges[a]; end=edges[b]
        }
        cuts=next
    }
    var warps by remember(pcm) { mutableStateOf(listOf<Warp>()) }
    val transients=remember(pcm) { info.cuts.map { (it*n.toLong()/10000).toInt() }.distinct().filter { it in 1 until n } }
    val width=max(1,n/zoom)
    val left=scroll.coerceIn(0,n-width)
    DisposableEffect(session) { onDispose { player.close() } }
    fun leave() {
        player.close()
        if(session.past.isEmpty() && cuts.isEmpty() && warps.isEmpty()) library.waveEditor=null else dialog="Discard"
    }
    BackHandler(enabled=!library.busy) { leave() }
    fun apply(transform: () -> AudioBuffer) {
        player.close()
        library.editWave(session,transform)
    }
    fun change(transform: (AudioBuffer)->AudioBuffer) {
        val a=start
        val b=end
        apply { pcm.splice(a,b,transform(pcm.section(a,b))) }
    }
    fun stretchBy(ratio: Double) {
        val a=start
        val b=end
        change { part ->
            val length=((b-a)*ratio).roundToInt()
            val segments=if(mode==2 && ratio in .26..3.99) transients.filter {
                it-a>pcm.rate/20 && b-it>pcm.rate/20
            }.map { Warp(it-a,((it-a)*ratio).roundToInt()) } else emptyList()
            part.stretch(length,pitch,mode,segments)
        }
    }
    fun audition(loop: Boolean) {
        runCatching {
            val part=pcm.section(start,end)
            player.play(part.data,part.channels==2,part.rate,loop)
        }.onFailure { library.message="Preview failed. Try a longer selection or a supported output rate." }
    }
    fun select(at: Int) {
        if(moveEnd) end=at.coerceIn(start+1,n) else start=at.coerceIn(0,end-1)
    }
    Column(Modifier.safeDrawingPadding().fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp),
        verticalArrangement=Arrangement.spacedBy(8.dp)) {
        Tools {
            Tool("‹ Close") { leave() }
            Text("Waveform",fontWeight=FontWeight.Bold,fontSize=22.sp)
            Tool("Save copy") { player.close(); dialog="Save" }
            Tool("Undo",session.past.isNotEmpty()) { player.close(); session.undo(true) }
            Tool("Redo",session.future.isNotEmpty()) { player.close(); session.undo(false) }
        }
        Text("${session.title}   ·   ${pcm.rate} Hz   ·   ${if(pcm.channels==1) "Mono" else "Stereo"}")
        Text("%.3f s".format(info.seconds)+"   ·   "+(info.bpm?.let { "≈ $it BPM" } ?: "BPM unknown")+
            "   ·   "+(info.root?.let { "≈ ${pitchLabel(it)}" } ?: "Root unknown"),color=Mint)
        val peaks=remember(pcm,left,width) {
            FloatArray(1000) { bin ->
                val first=left+bin.toLong()*width/1000
                val last=max(first+1,left+(bin+1L)*width/1000)
                val skip=max(1,(last-first).toInt()/100)
                var peak=0
                for(f in first.toInt() until last.toInt() step skip)
                    for(ch in 0 until pcm.channels) peak=max(peak,abs(pcm.data[f*pcm.channels+ch].toInt()))
                peak/32768f
            }
        }
        Tools {
            Tool("View ×$boost") { boost = if (boost == 4) 1 else boost*2 }
            Text("%.3f – %.3f s".format(start.toDouble()/pcm.rate,end.toDouble()/pcm.rate),color=Mint)
        }
        val window = LocalWindowInfo.current.containerSize
        val waveHeight = with(LocalDensity.current) {
            when {
                window.height.toDp() < 480.dp -> 124.dp
                window.width.toDp() >= 760.dp -> 224.dp
                else -> 172.dp
            }
        }
        Canvas(Modifier.fillMaxWidth().height(waveHeight).background(Panel)
            .pointerInput(pcm,left,width,moveEnd,start,end,tab,listen,cuts) {
                detectTapGestures {
                    val at=left+(it.x/size.width*width).roundToInt()
                    if(tab==1 && listen && cuts.isNotEmpty()) {
                        val frame=at.coerceIn(0,n-1)
                        start=cuts.lastOrNull { it<=frame } ?: 0
                        end=cuts.firstOrNull { it>frame } ?: n
                        audition(false)
                    } else select(at)
                }
            }) {
            fun x(i:Int)=((i-left)*size.width/width).coerceIn(0f,size.width)
            val mid=size.height/2
            drawRect(Mint.copy(alpha=.12f),Offset(x(start),0f),Size(x(end)-x(start),size.height))
            for (i in 1..7) {
                val px=size.width*i/8
                drawLine(Mist.copy(.18f),Offset(px,0f),Offset(px,size.height),1.dp.toPx())
            }
            drawLine(Mist.copy(.55f),Offset(0f,mid),Offset(size.width,mid),1.dp.toPx())
            peaks.forEachIndexed { i,v ->
                val px=i*size.width/peaks.size
                val h=(mid*v*boost).coerceIn(.6f,mid)
                drawLine(if(left+i*width.toLong()/peaks.size in start.toLong() until end.toLong()) Mint else Mist,Offset(px,mid-h),Offset(px,mid+h),max(1f,size.width/999))
            }
            fun line(at:Int,tint:Color,weight:Float) {
                if(at in left..left+width) drawLine(tint,Offset(x(at),0f),Offset(x(at),size.height),weight)
            }
            transients.forEach { line(it,Mist.copy(alpha=.55f),1.5f) }
            cuts.forEach { line(it,colors[2],4f) }
            warps.forEach { line(it.source,colors[1],4f); line(it.target,colors[4],3f) }
            line(start,Mint,6f)
            line(end,Lilac,6f)
            if(start in left..left+width) drawCircle(Mint,7.dp.toPx(),Offset(x(start),0f))
            if(end in left..left+width) drawCircle(Lilac,7.dp.toPx(),Offset(x(end),size.height))
        }
        Tools {
            Tool("Preview") { audition(false) }
            Tool("Loop") { audition(true) }
            Tool("Stop") { player.close() }
            Tool("Zoom +",width>32) { zoom*=2; scroll=(start-n/zoom/2).coerceAtLeast(0) }
            Tool("Zoom −",zoom>1) { zoom/=2 }
            Tool("All") { start=0; end=n; scroll=0; zoom=1 }
        }
        if(zoom>1) ValueSlider("View",left,0..n-width) { scroll=it }
        Tools {
            Tool(if(moveEnd) "Start $start" else "● Start $start") { moveEnd=false }
            Tool(if(moveEnd) "● End $end" else "End $end") { moveEnd=true }
            Tool("−1") { select((if(moveEnd) end else start)-1) }
            Tool("+1") { select((if(moveEnd) end else start)+1) }
            Text("%.3f s selected".format((end-start).toDouble()/pcm.rate))
        }
        if(n>1) RangeSlider(value=start.toFloat()..end.toFloat(),valueRange=0f..n.toFloat(),
            onValueChange={ range ->
                start=range.start.roundToInt().coerceIn(0,n-1)
                end=range.endInclusive.roundToInt().coerceIn(start+1,n)
            })
        Tools {
            listOf("Edit","Slices","Stretch","Warp").forEachIndexed { i,name ->
                Tool(if(i==tab) "✓ $name" else name) { tab=i }
            }
        }
        when(tab) {
            0 -> {
                Tools {
                    Tool("Crop",start!=0 || end!=n) { apply { pcm.section(start,end) } }
                    Tool("Copy") { session.clipboard=pcm.section(start,end) }
                    Tool("Cut",start>0 || end<n) {
                        session.clipboard=pcm.section(start,end)
                        apply { pcm.splice(start,end,null) }
                    }
                    val copy=session.clipboard
                    Tool("Paste",copy!=null) {
                        val cursor=if(moveEnd) end else start
                        apply { pcm.splice(cursor,cursor,copy) }
                    }
                    Tool("Crossfade",copy!=null) { change { it.crossfade(requireNotNull(copy)) } }
                }
                Tools {
                    listOf("Reverse","Normalize","DC removal","Silence").forEach { action ->
                        Tool(action) { change { it.edit(action) } }
                    }
                }
                Tools {
                    Tool("Fade in") { change { it.edit("Fade in") } }
                    Tool("Fade out") { change { it.edit("Fade out") } }
                    Tool("Apply gain") { change { it.edit("Gain",gain) } }
                }
                ValueSlider("Gain dB",gain,-48..18) { gain=it }
                Text("Tap the waveform to move the selected edge. Paste inserts there. Crossfade blends the selection into the clipboard, repeating short audio.")
            }
            1 -> {
                Text(if(listen) "Tap a slice on the waveform to hear it. Turn audition off to place cuts."
                    else "Orange lines are slice boundaries. Faint lines are detected attacks.")
                Tools {
                    val cursor=if(moveEnd) end else start
                    Tool("Split here",cursor in 1 until n && cursor !in cuts && cuts.size<63) { setBoundaries((cuts+cursor).sorted()) }
                    Tool("Transients",transients.isNotEmpty()) { setBoundaries(transients) }
                    Tool("Equal ×4",n>=4) { setBoundaries(equalCuts(n,4)) }
                    Tool("Clear") { setBoundaries(emptyList()) }
                    for(count in listOf(2,8,16,32,64)) {
                        Tool("Equal ×$count",n>=count) { setBoundaries(equalCuts(n,count)) }
                    }
                }
                Tools {
                    (listOf(0)+cuts+n).zipWithNext().forEachIndexed { i,(a,b) ->
                        Tool("Slice ${i+1}") {
                            start=a; end=b; zoom=1; scroll=0
                            if(listen) audition(false)
                        }
                    }
                }
                Tools {
                    Tool("Save slices",cuts.isNotEmpty()) { dialog="Slices" }
                    Tool(if(listen) "Audition on" else "Audition off") {
                        listen=!listen
                        if(!listen) player.close()
                    }
                    Tool("Quiet cuts",cuts.isNotEmpty()) {
                        setBoundaries(pcm.quietCuts(cuts))
                    }
                    Tool("Undo cut",cutHistory.isNotEmpty()) {
                        setBoundaries(cutHistory.removeAt(cutHistory.lastIndex),false)
                    }
                    val cursor=if(moveEnd) end else start
                    Tool("Remove cut",cursor in cuts) { setBoundaries(cuts-cursor) }
                }
            }
            2 -> {
                Tools {
                    listOf("Melodic","Vocal","Drums").forEachIndexed { i,name ->
                        Tool(if(i==mode) "✓ $name" else name) { mode=i }
                    }
                }
                val bar=library.current.beats
                Tools {
                    Text("Fit at $bpm BPM")
                    for(beats in listOf(1,2,bar,bar*2,bar*4).distinct().sorted()) {
                        val length=pcm.fitBeats(start,end,bpm,beats)
                        val label=if(beats==1) "1 beat" else "$beats beats"
                        Tool(label,length!=null) { stretchBy(requireNotNull(length).toDouble()/(end-start)) }
                    }
                }
                Text("Fit stretches the selection immediately. Choose pitch first. Limits are 25–400% and 8 MiB.")
                ValueSlider("Pitch · st",pitch,-12..12) { pitch=it }
                ValueSlider("Length %",duration,25..400) { duration=it }
                ValueSlider("Source BPM",sourceBpm,20..400) { sourceBpm=it }
                Tools {
                    Tool("Apply stretch") { stretchBy(duration/100.0) }
                    Tool("Sync $bpm BPM") { stretchBy(sourceBpm.toDouble()/bpm) }
                    Tool("Resample") { change { it.resample(max(1,(it.frames*duration/100.0).roundToInt())) } }
                }
                Text("Stretch keeps pitch and duration independent. Sync uses the source and project tempos. Resample changes pitch with duration and ignores semitones.")
            }
            3 -> {
                Text("Set the two selection edges at an attack and its destination. Choose a direction to move the attack. Purple marks the source and pink marks the target.")
                Tools {
                    Tool("Move right",start>0 && end<n && warps.size<63) { warps=(warps+Warp(start,end)).sortedBy { it.source } }
                    Tool("Move left",start>0 && end<n && warps.size<63) { warps=(warps+Warp(end,start)).sortedBy { it.source } }
                    Tool("Snap attacks",transients.isNotEmpty()) { warps=beatMarkers(transients,n,pcm.rate,bpm) }
                    Tool("Clear") { warps=emptyList() }
                }
                Tools {
                    warps.forEach { w -> Tool("${w.source} → ${w.target} ×") { warps=warps-w } }
                }
                Tool("Apply warp",warps.isNotEmpty()) { apply { pcm.stretch(n,0,2,warps) } }
            }
        }
        if(cuts.isNotEmpty() || warps.isNotEmpty()) Text("Save slices or apply warp before further audio edits. Editing resets markers.")
    }
    if(dialog=="Discard") Editor("Discard unsaved edits?",{dialog=""}) {
        Tool("Discard") { library.waveEditor=null }
    }
    if(dialog=="Save" || dialog=="Slices") Editor(if(dialog=="Save") "New WAV" else "New WAV slices",{dialog=""}) {
        var title by remember { mutableStateOf(session.title.substringBeforeLast('.')+" edit") }
        OutlinedTextField(title,{title=it.take(90)},label={Text("File name")},singleLine=true)
        Text("The original stays unchanged. Identical WAVs are reused.")
        Tool("Save to media",title.isNotBlank()) {
            library.saveWave(session,title,if(dialog=="Slices") cuts else emptyList(),false,false)
            dialog=""
        }
        if(session.row>=0 && dialog=="Save") {
            Text("Replacing this clip uses the full edit from frame zero. Crop first to use a selected range.")
            Tool("Replace clip",title.isNotBlank()) { library.saveWave(session,title,emptyList(),true,false); dialog="" }
            Tool("Loop in clip",title.isNotBlank()) { library.saveWave(session,title,emptyList(),true,true); dialog="" }
        }
    }
}

@Composable
private fun ValueSlider(label:String,value:Int,range:IntRange,change:(Int)->Unit) {
    Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
        Text("$label  $value",Modifier.width(130.dp))
        Slider(value.toFloat(),{change(it.roundToInt())},Modifier.weight(1f),valueRange=range.first.toFloat()..range.last.toFloat())
    }
}
