package studio.pocket

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToLong

data class TakePlan(val bpm: Int, val beats: Int, val channels: Int, val countBars: Int,
                    val startBar: Int, val bars: Int, val passes: Int, val latencyMs: Int,
                    val mappedStart:Long?=null,val mappedLength:Long?=null) {
    init {
        require(bpm in 20..400 && beats in 2..7 && channels in 1..2 && countBars in 0..2)
        require(startBar in 0..255 && bars in 0..128 && passes in 1..8 && latencyMs in 0..500)
        require(bars>0 || passes==1)
    }
    private fun frames(bars: Int)=(bars*beats*2880000.0/bpm).roundToLong()
    val lead=frames(countBars)
    val punch=mappedStart ?: frames(startBar)
    val first=lead+punch+latencyMs*48L
    val length=mappedLength ?: frames(bars)
    val startStep=startBar*beats*4
}

// Preview state is thread-local. Build the same clock as playback off the capture thread.
private fun <T> Lane.withTempoMap(bpm:Int,block:()->T):T {
    NativeEngine.previewMode(true)
    try {
        NativeEngine.automate(channel,target,packet())
        NativeEngine.mappedFrame(0,bpm)
        return block()
    } finally { NativeEngine.previewMode(false) }
}

fun TakePlan.forSong(song:SongLayout):TakePlan {
    val lane=song.automation.find { it.target==TEMPO_LANE } ?: return this
    return lane.withTempoMap(bpm) {
        val start=NativeEngine.mappedFrame(startStep.toLong()*STEP,bpm)
        val end=NativeEngine.mappedFrame((startBar+bars).toLong()*beats*PPQ,bpm)
        copy(mappedStart=start,mappedLength=end-start)
    }
}

// Sequential capture writer. Each pass is an independent dry PCM file.
// Timeline positions count frames, never interleaved samples.
class TakeWriter(private val folder: File, val plan: TakePlan, private val budget: Long) : AutoCloseable {
    private var file: RandomAccessFile?=null
    private val buffer=ByteBuffer.allocate(16384).order(ByteOrder.LITTLE_ENDIAN)
    val files=mutableListOf<File>()
    var written=0L
        private set
    private val maximum=if(plan.length==0L) (budget-44).coerceAtLeast(0)/(2*plan.channels)
        else plan.length*plan.passes
    init {
        require(maximum>0 && maximum*plan.channels*2+44*plan.passes<=budget) {
            "Insufficient project media space. Shorten the take or remove unused samples."
        }
    }
    val full get()=written>=maximum
    fun append(pcm: ShortArray, samples: Int, frame: Long) {
        val channels=plan.channels
        require(samples in 0..minOf(pcm.size,8192) && samples%channels==0)
        var offset=(plan.first-frame).coerceIn(0,samples.toLong()/channels).toInt()
        while(!full && offset<samples/channels) {
            val span=if(plan.length>0) plan.length else maximum
            if(file==null) {
                val path=File(folder,"take-${files.size+1}.wav")
                val stream=RandomAccessFile(path,"rw")
                file=stream
                stream.setLength(44)
                stream.seek(44)
                files.add(path)
            }
            val n=minOf((samples/channels-offset).toLong(),span-written%span,maximum-written).toInt()
            buffer.clear()
            buffer.asShortBuffer().put(pcm,offset*channels,n*channels)
            file!!.write(buffer.array(),0,n*channels*2)
            written+=n
            offset+=n
            if(written%span==0L) close()
        }
    }
    override fun close() {
        val stream=file ?: return
        file=null
        stream.use {
            finishWave(it,plan.channels)
            it.fd.sync()
        }
    }
}

fun ProjectStore.addTakes(p: Project, row: Int, plan: TakePlan, files: List<File>): Project {
    require(files.isNotEmpty()) { "Stopped before punch-in. No audio captured." }
    val a=p.arrangement
    val track=a.tracks[row]
    var next=p
    val group=System.currentTimeMillis()
    val takes=files.mapIndexed { i,file ->
        val wave=Wave.inspect(file)
        val digest=java.security.MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val bytes=ByteArray(32768)
            while(true) {
                val n=input.read(bytes)
                if(n<0) break
                digest.update(bytes,0,n)
            }
        }
        val hash=digest.digest().joinToString("") { "%02x".format(it) }
        if(next.assets.none { it.hash==hash } || !mediaFile(Asset("take",hash)).exists())
            next=file.inputStream().use { attach(next,"${track.name} · $group · ${i+1}.wav",it) }
        val steps=if(plan.length>0 && wave.bytes.toLong()==plan.length*plan.channels*2)
            plan.bars*plan.beats*4 else a.automation.find { it.target==TEMPO_LANE }?.withTempoMap(p.bpm) {
                val start=NativeEngine.mappedFrame(plan.startStep.toLong()*STEP,p.bpm)
                NativeEngine.stepsAt(start+wave.bytes.toLong()/(wave.channels*2))-plan.startStep
            }?.coerceAtLeast(1) ?: wave.steps(p.bpm)
        Clip(plan.startStep,steps,hash,gain=100,muted=i!=files.lastIndex,takeGroup=group)
    }
    return next.copy(arrangement=a.replace(row,track.copy(clips=track.clips+takes,frozen="")))
}

fun Track.chooseTake(index: Int): Track {
    val clip=clips[index]
    require(clip.takeGroup!=0L)
    return copy(clips=clips.mapIndexed { i,c ->
        if(c.takeGroup==clip.takeGroup && c.start==clip.start) c.copy(muted=i!=index) else c
    },frozen="")
}

// An interrupted capture may have a placeholder header. Recover complete frames only.
fun finishWave(file: RandomAccessFile, channels: Int) {
    require(channels in 1..2 && file.length() in 44L..67108864L)
    val size=(file.length()-44).toInt()/(2*channels)*(2*channels)
    file.setLength(size+44L)
    val header=ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
    header.put("RIFF".toByteArray()).putInt(size+36).put("WAVEfmt ".toByteArray()).putInt(16)
        .putShort(1).putShort(channels.toShort()).putInt(48000).putInt(96000*channels)
        .putShort((2*channels).toShort()).putShort(16).put("data".toByteArray()).putInt(size)
    file.seek(0)
    file.write(header.array())
}

data class PendingAudio(val folder: File, val channels: Int, val startBar: Int) {
    val files get()=folder.listFiles().orEmpty().filter {
        it.name.startsWith("take-") && it.extension=="wav" && it.length()>=44+channels*2L
    }.sortedBy { it.name }
    fun recover(store: ProjectStore,p: Project,row: Int): Project {
        val takes=files
        takes.forEach { f -> RandomAccessFile(f,"rw").use { finishWave(it,channels) } }
        return store.addTakes(p,row,TakePlan(p.bpm,p.beats,channels,0,startBar,0,1,0),takes)
    }
}

fun pendingAudio(root: File): List<PendingAudio> = root.listFiles().orEmpty()
    .filter { it.isDirectory && it.name.startsWith("record-") }.mapNotNull { dir ->
        runCatching {
            val (channels,start)=File(dir,"format").readText().split(",").map(String::toInt)
            require(channels in 1..2 && start in 0..255)
            PendingAudio(dir,channels,start).takeIf { it.files.isNotEmpty() }
        }.getOrNull()
    }
