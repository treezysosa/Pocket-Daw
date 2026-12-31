package studio.pocket

import java.io.*
import java.nio.*
import java.util.zip.*
import kotlin.math.*
import kotlin.random.Random

data class MixOptions(val rate:Int=48000,val bits:Int=24,val start:Int=0,val end:Int=0,
    val tail:Int=2,val normalize:Boolean=false,val dither:Boolean=false,val source:Int=MASTER,val dry:Boolean=false,
    val loudness:LoudnessTarget?=null) {
    init { require(!normalize || loudness==null) }
    init {
        require(rate==48000 || rate==44100)
        require(bits in listOf(16,24,32) && start>=0 && end>=0 && tail in 0..30)
        require(source in 0..63 || source==RACK_BUS || source==MASTER)
    }
}

fun SongLayout.renderSteps():Int {
    val end=tracks.maxOf { t -> t.clips.maxOfOrNull { it.end } ?: 0 }
    return max(end,if(rack.packet().isNotEmpty()) rack.length else 0)
}

fun wavHeader(opt:MixOptions,frames:Long):ByteArray {
    val stride=opt.bits/4
    val size=frames*stride
    require(frames>0 && size<=0xffffffffL-36) { "WAV exceeds 4 GiB. Shorten the range." }
    return ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
        put("RIFF".toByteArray()); putInt((36+size).toInt()); put("WAVEfmt ".toByteArray())
        putInt(16); putShort(if(opt.bits==32) 3 else 1); putShort(2)
        putInt(opt.rate); putInt(opt.rate*stride); putShort(stride.toShort()); putShort(opt.bits.toShort())
        put("data".toByteArray()); putInt(size.toInt())
    }.array()
}

class Pcm(private val opt:MixOptions) {
    private val bytes=ByteBuffer.allocate(32768).order(ByteOrder.LITTLE_ENDIAN)
    private val random=Random(17)
    fun write(out:OutputStream,data:FloatArray,n:Int,scale:Double) {
        bytes.clear()
        val limit=1 shl (opt.bits-1)
        for(i in 0 until n*2) {
            val sample=data[i]*scale
            if(opt.bits==32) bytes.putFloat(sample.toFloat()) else {
                val noise=if(opt.dither) random.nextDouble()-random.nextDouble() else 0.0
                val v=(sample*limit+noise).roundToInt().coerceIn(-limit,limit-1)
                bytes.putShort(v.toShort())
                if(opt.bits==24) bytes.put((v shr 16).toByte())
            }
        }
        out.write(bytes.array(),0,bytes.position())
    }
}

// JNI graph ownership is thread-local. Do not suspend inside this function.
fun ProjectStore.mix(p:Project,opt:MixOptions,out:OutputStream,mp3:Boolean=false,progress:(Double)->Unit={}) {
    require(!opt.dry || opt.source!=MASTER)
    val end=if(opt.end==0) p.arrangement.renderSteps() else opt.end
    require(end>opt.start && end<=END) { "Add clips or a rack pattern and check the export range." }
    var scale=1.0
    val passes=if(opt.normalize || opt.loudness!=null) 2 else 1
    repeat(passes) { pass ->
        val encode=pass==passes-1
        check(NativeEngine.exportGraph(true)) { "Insufficient memory for rendering" }
        try {
            prepare(p,streamClips=true)
            check(NativeEngine.exportSetup(opt.rate,p.bpm,opt.source,opt.dry)) { "Cannot prepare this mix" }
            val start=NativeEngine.exportFrame(opt.start*STEP.toLong())
            val last=NativeEngine.exportFrame(end*STEP.toLong())
            val stop=last+opt.tail.toLong()*opt.rate
            val header=wavHeader(opt,stop-start)
            if(encode && !mp3) out.write(header)
            val data=FloatArray(8192)
            val pcm=Pcm(opt)
            val meter=if(!encode && opt.loudness!=null) Analyzer(opt.rate) else null
            var peak=0.0
            var frame=0L
            var next=0L
            (if(mp3 && encode) Mp3(out,opt.rate) else null).use { encoder ->
                while(frame<stop) {
                    if(frame>=next) {
                        progress((pass+frame.toDouble()/stop)/passes)
                        next=frame+opt.rate/5
                    }
                    val n=minOf(4096L,(if(frame<start) start else stop)-frame).toInt()
                    NativeEngine.exportAudio(data,n,last)
                    if(frame>=start) {
                        for(i in 0 until 2*n) {
                            check(data[i].isFinite()) { "Non-finite signal. Check insert settings." }
                            if(!encode && meter==null) peak=max(peak,abs(data[i].toDouble()))
                        }
                        meter?.feed(data,2*n)
                        if(encode) {
                            if(encoder!=null) encoder.encode(data,n,scale)
                            else pcm.write(out,data,n,scale)
                        }
                    }
                    frame+=n
                }
            }
            if(meter!=null) scale=meter.finishGain(requireNotNull(opt.loudness))
            else if(!encode && peak>0) scale=.99/peak
        } finally { NativeEngine.exportGraph(false) }
    }
    progress(1.0)
}

data class MidiPart(val name:String,val notes:List<Note>)
fun SongLayout.parts(source:Int=MASTER):List<MidiPart> {
    val result=mutableListOf<MidiPart>()
    var count=0
    fun add(notes:MutableList<Note>,n:Note,offset:Long) {
        require(++count<=65536 && n.end+offset<=MAX_TICK) { "MIDI exceeds 65,536 notes or the tick limit" }
        notes.add(n.copy(tick=(n.tick+offset).toInt()))
    }
    tracks.forEachIndexed { index,t ->
        if(source!=MASTER && source!=index) return@forEachIndexed
        val notes=mutableListOf<Note>()
        t.clips.filter { it.source.isEmpty() && !it.muted }.forEach { c ->
            c.rollNotes().filterNot { it.muted }.forEach { add(notes,it,c.start.toLong()*STEP) }
        }
        if(notes.isNotEmpty()) result.add(MidiPart(t.name,notes))
    }
    if(!rack.bypass && (source==MASTER || source==RACK_BUS)) {
        val end=renderSteps()*STEP.toLong()
        val hits=rack.triggers()
        val length=rack.length*STEP
        val notes=mutableListOf<Note>()
        if(hits.isNotEmpty()) {
            require(end<=MAX_TICK) { "MIDI timeline is too long" }
            for(cycle in 0 until (if(rack.loop) ((end+length-1)/length).toInt() else 1)) {
                val offset=cycle.toLong()*length
                for(hit in hits) if(hit.note.tick+offset<end && chanceRoll(hit.group,cycle)<hit.chance)
                    add(notes,hit.note.copy(duration=min(hit.note.duration,(end-offset-hit.note.tick).toInt())),offset)
            }
        }
        if(notes.isNotEmpty()) result.add(MidiPart("Channel Rack",notes))
    }
    return result
}

fun ProjectStore.desktop(p:Project,opt:MixOptions,out:OutputStream,progress:(Double)->Unit) {
    val a=p.arrangement
    val parts=a.parts()
    val channels=a.tracks.indices.filter { a.tracks[it].clips.isNotEmpty() }+
        (if(a.rack.packet().isNotEmpty()) listOf(RACK_BUS) else emptyList())
    require(channels.isNotEmpty()) { "No audio to export" }
    val config=opt.copy(start=0,end=0,normalize=false,loudness=null)
    ZipOutputStream(object:FilterOutputStream(out) { override fun close()=flush()
        override fun write(b:ByteArray,off:Int,len:Int)=out.write(b,off,len) }).use { zip ->
        fun entry(name:String,write:()->Unit) {
            zip.putNextEntry(ZipEntry(name))
            write()
            zip.closeEntry()
        }
        val renders=listOf(MASTER)+channels
        renders.forEachIndexed { i,id ->
            val path=if(id==MASTER) "Master.wav" else "Stems/${id+1}.wav"
            entry(path) {
                mix(p,config.copy(source=id,dry=id!=MASTER && config.dry),zip) { progress((i+it)/renders.size) }
            }
        }
        if(parts.isNotEmpty()) {
            entry("Song.mid") { Midi.song(zip,p,parts) }
            parts.forEachIndexed { i,part -> entry("MIDI/${i+1}.mid") { Midi.song(zip,p,listOf(part)) } }
        }
        entry("Arrangement.txt") {
            val text=buildString {
                appendLine("Project ${p.name} | ${p.bpm} BPM | ${p.beats}/4 | PPQ $PPQ | step $STEP ticks")
                appendLine("Align WAV files at zero. Stems are ${if(config.dry) "pre-insert" else "post-fader before groups and sends"}.")
                channels.forEach { id ->
                    val t=a.tracks.getOrNull(id)
                    appendLine("Stem ${id+1} ${t?.name ?: "Channel Rack"}")
                    t?.clips?.forEach { appendLine("  start ${it.start} length ${it.length} offset ${it.offset} mute ${it.muted} source ${it.source.ifEmpty { "pattern" }}") }
                }
                a.markers.forEach { (step,name)->appendLine("Marker $step $name") }
                parts.forEachIndexed { i,v->appendLine("MIDI ${i+1} ${v.name}") }
            }
            zip.write(text.toByteArray())
        }
        entry("Automation.tsv") {
            zip.write("channel\tparameter\ttick\tvalue\tcurve\n".toByteArray())
            a.automation.forEach { lane ->
                val param=a.controls(lane.channel,p.bpm).find { it.id==lane.target }?.name ?: lane.target.toString()
                lane.points.forEach { zip.write("${lane.channel+1}\t$param\t${it.tick}\t${it.value}\t${it.curve}\n".toByteArray()) }
            }
        }
    }
}
