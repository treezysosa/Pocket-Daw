package studio.pocket

import android.media.*
import java.io.*
import java.nio.ByteBuffer

enum class Delivery(val title:String,val ext:String,val mime:String,val codec:String?=null) {
    WAV("WAV","wav","audio/wav"), MP3("MP3","mp3","audio/mpeg"),
    AAC("AAC · M4A","m4a","audio/mp4",MediaFormat.MIMETYPE_AUDIO_AAC),
    FLAC("FLAC","flac","audio/flac",MediaFormat.MIMETYPE_AUDIO_FLAC),
    OGG("Ogg Opus","ogg","audio/ogg",MediaFormat.MIMETYPE_AUDIO_OPUS),
    MIDI("MIDI","mid","audio/midi"), DESKTOP("Desktop ZIP","zip","application/zip"),
    PROJECT("Project","psdaw","application/octet-stream");

    fun format(rate:Int)=MediaFormat.createAudioFormat(requireNotNull(codec),rate,2).apply {
        if(this@Delivery==AAC) setInteger(MediaFormat.KEY_AAC_PROFILE,MediaCodecInfo.CodecProfileLevel.AACObjectLC)
        if(this@Delivery==FLAC) setInteger(MediaFormat.KEY_FLAC_COMPRESSION_LEVEL,5)
        else setInteger(MediaFormat.KEY_BIT_RATE,if(this@Delivery==OGG) 128000 else 192000)
    }
    fun supported(rate:Int)=codec==null || (this!=OGG || rate==48000) && runCatching {
        MediaCodecList(MediaCodecList.REGULAR_CODECS).findEncoderForFormat(format(rate))!=null
    }.getOrDefault(false)
}

private fun ByteBuffer.copyBytes()=ByteArray(remaining()).also { get(it) }

// The input is our canonical 44-byte header stereo PCM16 render.
private fun transcode(wav:File,dest:File,kind:Delivery,rate:Int,progress:(Double)->Unit) {
    val bytes=wav.length()-44L
    require(bytes>0 && bytes%4==0L) { "Incomplete PCM render" }
    val format=kind.format(rate)
    val name=MediaCodecList(MediaCodecList.REGULAR_CODECS).findEncoderForFormat(format)
        ?: error("No ${kind.title} encoder at $rate Hz")
    val codec=MediaCodec.createByCodecName(name)
    var mux:MediaMuxer?=null
    var raw:OutputStream?=null
    var header=false
    var track=-1
    fun config(buffer:ByteBuffer) {
        if(raw!=null && !header) {
            val bytes=buffer.copyBytes()
            require(bytes.size>=42 && String(bytes,0,4,Charsets.US_ASCII)=="fLaC") { "Unsupported FLAC configuration" }
            raw!!.write(bytes)
            header=true
        }
    }
    try {
        if(kind==Delivery.FLAC) raw=dest.outputStream().buffered()
        else mux=MediaMuxer(dest.path,if(kind==Delivery.AAC) MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4
            else MediaMuxer.OutputFormat.MUXER_OUTPUT_OGG)
        codec.configure(format,null,null,MediaCodec.CONFIGURE_FLAG_ENCODE)
        codec.start()
        val info=MediaCodec.BufferInfo()
        RandomAccessFile(wav,"r").use { file ->
            file.seek(44L)
            val temp=ByteArray(16384)
            var sent=0L
            var ended=false
            var stalls=0
            while(true) {
                progress(sent.toDouble()/bytes)
                check(stalls++<1000) { "Encoder timed out" }
                if(!ended) {
                    val i=codec.dequeueInputBuffer(5000)
                    if(i>=0) {
                        val input=codec.getInputBuffer(i)!!
                        input.clear()
                        val n=minOf(input.remaining().toLong(),temp.size.toLong(),bytes-sent).toInt()/4*4
                        ended=sent==bytes
                        check(ended || n>0)
                        file.readFully(temp,0,n)
                        input.put(temp,0,n)
                        codec.queueInputBuffer(i,0,n,sent.toLong()*250000/rate,
                            if(ended) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0)
                        sent+=n
                        stalls=0
                    }
                }
                val i=codec.dequeueOutputBuffer(info,if(ended) 10000 else 1000)
                if(i==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    if(mux!=null) {
                        track=mux.addTrack(codec.outputFormat)
                        mux.start()
                    } else codec.outputFormat.getByteBuffer("csd-0")?.let { config(it.duplicate()) }
                } else if(i>=0) {
                    stalls=0
                    val b=codec.getOutputBuffer(i)!!
                    if(info.size>0) {
                        if(info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG!=0) config(b)
                        else if(mux!=null) mux.writeSampleData(track,b,info)
                        else {
                            check(header) { "Missing FLAC header" }
                            raw!!.write(b.copyBytes())
                        }
                    }
                    codec.releaseOutputBuffer(i,false)
                    if(info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM!=0) break
                }
            }
        }
        mux?.stop()
        raw?.flush()
        check(dest.length()>42) { "Empty encoded file" }
    } finally {
        codec.release()
        runCatching { mux?.release() }
        raw?.close()
    }
}

fun ProjectStore.deliver(p:Project,kind:Delivery,opt:MixOptions,dest:File,progress:(Double)->Unit) {
    if(kind.codec!=null) {
        val file=File.createTempFile("pcm-",".wav",dest.parentFile)
        try {
            file.outputStream().buffered().use { mix(p,opt.copy(bits=16),it) { v->progress(v*.55) } }
            transcode(file,dest,kind,opt.rate) { progress(.55+it*.45) }
        } finally { file.delete() }
    } else dest.outputStream().buffered().use { out ->
        when(kind) {
            Delivery.MIDI -> {
                val parts=p.arrangement.parts(opt.source)
                require(parts.isNotEmpty()) { "No MIDI notes in this selection" }
                Midi.song(out,p,parts)
            }
            Delivery.DESKTOP -> desktop(p,opt,out,progress)
            Delivery.PROJECT -> export(p,out)
            else -> mix(p,opt,out,kind==Delivery.MP3,progress)
        }
    }
    progress(1.0)
}
