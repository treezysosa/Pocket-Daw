package studio.pocket

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*
import kotlin.math.*

private val gold=Color(0xFFFFB56B)
private val ice=Color(0xFF89B9FF)
private fun level(v:Double?)=if(v==null || v< -100) "—" else "%.1f".format(v)

@Composable
internal fun MasterPanel(library:Library,rate:Int,exit:()->Unit) {
    val song=library.current.arrangement
    val strip=song.strip(MASTER)
    val open=rate>0
    var targets by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var preset by remember { mutableStateOf<String?>(null) }
    var mono by remember { mutableStateOf(false) }
    var bypass by remember { mutableStateOf(false) }
    var pcm by remember { mutableStateOf(false) }
    var compare by remember { mutableStateOf(false) }
    var view by remember { mutableStateOf("Spectrum") }
    var resolution by remember { mutableIntStateOf(4096) }
    var channel by remember { mutableIntStateOf(0) }
    var zoom by remember { mutableIntStateOf(1) }
    var span by remember { mutableIntStateOf(1) }
    var tuning by remember { mutableIntStateOf(440) }
    var hold by remember { mutableStateOf(true) }
    var reset by remember { mutableIntStateOf(0) }
    var reading by remember { mutableStateOf<Reading?>(null) }
    var sampleRate by remember { mutableIntStateOf(48000) }
    var missed by remember { mutableIntStateOf(0) }
    var highest by remember { mutableStateOf(doubleArrayOf()) }
    val mode=1+(if(bypass) 2 else 0)+(if(mono) 4 else 0)+(if(compare) 8 else 0)+(if(pcm) 16 else 0)
    DisposableEffect(Unit) {
        onDispose {
            NativeEngine.masterMode(0)
            library.reference=null
        }
    }
    LaunchedEffect(rate,reset,mode) {
        NativeEngine.masterMode(if(open) mode else 0)
        if(!open) return@LaunchedEffect
        sampleRate=rate
        val analyzer=Analyzer(rate)
        val buffer=FloatArray(131072)
        NativeEngine.masterRead(buffer)
        val drops=NativeEngine.masterRead(null)
        missed=0
        reading=null
        highest=doubleArrayOf()
        var previous=-1
        while(isActive) {
            delay(70)
            val count=NativeEngine.masterRead(buffer)
            if(count==0) continue
            missed=NativeEngine.masterRead(null)-drops
            val n=resolution
            val source=channel
            val result=withContext(Dispatchers.Default) {
                analyzer.feed(buffer,count)
                analyzer.read(n,source)
            }
            val old=highest
            highest=if(!hold || old.size!=result.bins.size || previous!=source) result.bins
                else DoubleArray(old.size) { max(old[it],result.bins[it]) }
            previous=source
            reading=result
        }
    }
    if(editing) {
        EffectsPanel(library,open,MASTER) { editing=false }
        return
    }
    BackHandler(onBack=exit)
    Tools {
        Tool("‹ Mixer",click=exit)
        Text("Mastering",fontSize=23.sp)
        Tool("Master inserts") { editing=true }
        Box {
            var show by remember { mutableStateOf(false) }
            Tool("Presets",!open) { show=true }
            DropdownMenu(show,{show=false}) {
                masteringPresets.keys.forEach { name ->
                    DropdownMenuItem({Text(name)},{show=false;preset=name})
                }
            }
        }
        Tool("Loudness goal") { targets=true }
        Tool("Undo",!open && library.canUndo) { library.history(true) }
        Tool("Reset meters") { reading=null; highest=doubleArrayOf(); missed=0; reset++ }
    }
    if(targets) Editor("Loudness goal",{ targets=false },"Done") {
        TargetControls(library)
        val r=reading
        when {
            compare || bypass || mono || pcm -> Text("Use the processed stereo mix and reset meters.")
            missed>0 -> Text("Reset meters and replay the mix.")
            r==null || r.integrated < -70 -> Text("Play at least 400 ms of audible music.")
            else -> {
                val gain=library.loudnessTarget.gainDb(r.integrated,r.maximum)
                Text("Measured ${level(r.integrated)} LUFS · ${level(r.maximum)} dBTP")
                Text("Gain %+.1f dB".format(gain),color=Mint)
                Text("Estimate ${level(r.integrated+gain)} LUFS · ${level(r.maximum+gain)} dBTP")
                if(r.integrated+gain < library.loudnessTarget.lufs-.05)
                    Text("Peak ceiling or gain limit prevents reaching the goal.")
            }
        }
        Text("Based on playback since reset. Enable Match LUFS in Export to measure the complete render. Mixer levels stay unchanged.")
    }
    preset?.let { name ->
        Editor("Apply $name?",{preset=null}) {
            Text("Replace the master inserts with EQ, compression, multiband, saturation, stereo spread and limiting. Existing slot automation stays in place.")
            Tool("Apply chain",!open) {
                library.arrange(song.withStrip(MASTER,strip.mastered(name)))
                preset=null
            }
        }
    }
    Tools {
        Tool(if(bypass) "B · Bypassed" else "A · Processed",strip.effects.inserts.isNotEmpty() || bypass) { bypass=!bypass }
        Tool(if(mono) "Mono" else "Stereo") { mono=!mono }
        Tool(if(pcm) "PCM16 on" else "PCM16 preview") { pcm=!pcm }
        Box {
            var show by remember { mutableStateOf(false) }
            val files=library.current.assets
            Tool(files.find { it.hash==library.reference }?.name ?: "Reference WAV",!open && !library.busy) { show=true }
            DropdownMenu(show,{show=false}) {
                DropdownMenuItem({Text(if(files.isEmpty()) "Attach a WAV in Projects" else "No reference")},{
                    library.reference=null; compare=false; show=false
                })
                files.forEach { asset ->
                    DropdownMenuItem({Text(asset.name)},{library.reference=asset.hash;compare=false;show=false})
                }
            }
        }
        Tool(if(compare) "Listen to mix" else "Listen to reference",library.reference!=null) { compare=!compare }
    }
    val r=reading
    Block {
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
            listOf("M · LUFS" to r?.momentary,"S · LUFS" to r?.shortTerm,"I · LUFS" to r?.integrated,
                "LRA · LU" to r?.range,"MAX · dBTP" to r?.maximum).forEach { (label,value) ->
                Column(Modifier.weight(1f)) {
                    Text(label,fontSize=10.sp,color=Color.LightGray)
                    Text(level(value),fontSize=18.sp,color=if(label.startsWith("MAX") && (value ?: -1.0)>=0) gold else Mint)
                }
            }
        }
        val tp=r?.peak ?: -160.0
        Canvas(Modifier.fillMaxWidth().height(7.dp)) {
            drawRect(Ink)
            drawRect(if(tp>=0) gold else Mint,size=Size(size.width*((tp+60)/60).toFloat().coerceIn(0f,1f),size.height))
        }
        Text(when {
            missed>0 -> "$missed dropped analysis blocks · reset meters"
            r==null -> "Press Play to analyze the master bus"
            else -> "True peak  ${level(tp)} dBTP   ·   ${sampleRate/1000f} kHz   " +
                (if(r.maximum>=0) " · OVER" else "") + (if(!open) " · Held" else "")
        },color=if(missed>0 || (r?.maximum ?: -1.0)>=0) gold else Color.LightGray)
    }
    Tools {
        for(name in listOf("Spectrum","Scope","Stereo field","Tuner"))
            Tool(if(view==name) "✓ $name" else name) { view=name }
    }
    Block {
        Plot(view,r,sampleRate,if(hold) highest else doubleArrayOf(),zoom,span,tuning)
        Tools {
            when(view) {
                "Spectrum","Tuner" -> {
                    Tool("FFT $resolution") { resolution=if(resolution==8192) 1024 else resolution*2 }
                    Tool(listOf("L + R","Left","Right")[channel]) { channel=(channel+1)%3 }
                    if(view=="Spectrum") Tool(if(hold) "Hold on" else "Hold off") { hold=!hold }
                    else {
                        Tool("−",tuning>400) { tuning-- }
                        Text("A4 · $tuning Hz")
                        Tool("+",tuning<480) { tuning++ }
                    }
                }
                "Scope" -> {
                    Tool("Gain ×$zoom") { zoom=if(zoom==8) 1 else zoom*2 }
                    Tool("%.1f ms".format(1000.0*(r?.left?.size ?: resolution)/span/sampleRate)) {
                        span=if(span==16) 1 else span*2
                    }
                    Text("L",color=Mint); Text("R",color=ice)
                }
                else -> {
                    Text("Correlation  %.2f".format(r?.correlation ?: 0.0))
                    Text("Balance  %+.0f%%".format(100*(r?.balance ?: 0.0)),color=ice)
                }
            }
        }
    }
    Text("${strip.effects.inserts.size} master inserts · "+strip.effects.inserts.joinToString(" / ") { it.type.name })
    Text("Monitoring changes reset measurements. Reference loops from song start. PCM16 preview clamps and rounds the output. Presets are starting points.")
}

@Composable
private fun Plot(view:String,r:Reading?,rate:Int,hold:DoubleArray,zoom:Int,span:Int,tuning:Int) {
    val hz=r?.hz ?: 0.0
    val midi=if(hz>0) 69+12*log2(hz/tuning) else 69.0
    val cents=100*(midi-midi.roundToInt())
    if(view=="Tuner") Text(if(hz>0) "%s     %.2f Hz     %+.1f cents".format(pitchLabel(midi.roundToInt()),hz,cents)
        else "Play a sustained single note",fontSize=20.sp,color=Mint)
    Canvas(Modifier.fillMaxWidth().height(if(view=="Tuner") 96.dp else 176.dp)
        .semantics { contentDescription="Master $view" }) {
        val w=size.width; val h=size.height
        val grid=Color.White.copy(.12f)
        for(i in 0..4) drawLine(grid,Offset(0f,h*i/4),Offset(w,h*i/4))
        if(view=="Tuner") {
            for(i in 0..20) drawLine(if(i==10) Mint else grid,Offset(i*w/20,0f),Offset(i*w/20,h))
            val x=w*(.5f+cents.toFloat()/100)
            if(hz>0) drawLine(gold,Offset(x,0f),Offset(x,h),3.dp.toPx())
        } else if(view=="Spectrum") {
            fun x(f:Double)=w*(ln(f/20)/ln(rate/40.0)).toFloat()
            val paint=android.graphics.Paint().apply { color=android.graphics.Color.LTGRAY; textSize=11.sp.toPx() }
            for(f in listOf(20,100,500,2000,10000)) if(f<rate/2) {
                val at=x(f.toDouble())
                drawLine(grid,Offset(at,0f),Offset(at,h))
                drawContext.canvas.nativeCanvas.drawText(if(f>=1000) "${f/1000}k" else "$f",at,h-2,paint)
            }
            fun line(data:DoubleArray,color:Color) {
                val path=Path()
                path.moveTo(0f,h)
                for(i in 1 until data.size) {
                    val f=rate.toDouble()*i/(2*data.size)
                    if(f>=20) path.lineTo(x(f),h*(-data[i]/96).toFloat().coerceIn(0f,1f))
                }
                drawPath(path,color,style=androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()))
            }
            if(r!=null) {
                if(hold.size==r.bins.size) line(hold,gold.copy(.65f))
                line(r.bins,Mint)
            }
        } else if(view=="Scope" && r!=null) {
            fun trace(data:FloatArray,mid:Float,color:Color) {
                val n=data.size/span
                val path=Path()
                for(i in 0 until n) {
                    val y=h*(mid-.24f*(data[data.size-n+i]*zoom).coerceIn(-1f,1f))
                    if(i==0) path.moveTo(0f,y) else path.lineTo(w*i/(n-1),y)
                }
                drawPath(path,color,style=androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
            }
            trace(r.left,.25f,Mint); trace(r.right,.75f,ice)
        } else if(view=="Stereo field") {
            drawLine(grid,Offset(w/2,0f),Offset(w/2,h))
            if(r!=null) for(i in r.left.indices step 2) {
                val x=(r.left[i]-r.right[i]).coerceIn(-2f,2f)
                val y=(r.left[i]+r.right[i]).coerceIn(-2f,2f)
                drawCircle(Mint.copy(.42f),1.5.dp.toPx(),Offset(w/2+h*x/4,h/2-h*y/4))
            }
        }
    }
    if(view=="Spectrum") Text("20 Hz – ${rate/2000.0} kHz   ·   −96 to 0 dBFS",fontSize=12.sp)
}

@Composable
internal fun TargetControls(library: Library) {
    val target=library.loudnessTarget
    Tools {
        Text("LUFS")
        for (goal in listOf(-14,-16,-18,-23,-12)) {
            Tool(if(target.lufs==goal) "✓ $goal" else "$goal") {
                library.loudnessTarget=target.copy(lufs=goal)
            }
        }
    }
    Tools {
        Text("Ceiling")
        for (limit in listOf(-1,-2,-3)) {
            Tool(if(target.ceiling==limit) "✓ $limit dBTP" else "$limit dBTP") {
                library.loudnessTarget=target.copy(ceiling=limit)
            }
        }
    }
}
