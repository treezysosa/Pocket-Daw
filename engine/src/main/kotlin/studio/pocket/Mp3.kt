package studio.pocket

import de.sciss.jump3r.mp3.*
import de.sciss.jump3r.mpg.MPGLib
import java.io.*

/** Jump3r's integer API avoids the desktop javax.sound wrapper. */
class Mp3(private val out:OutputStream,rate:Int):Closeable {
    private val lame=Lame()
    private val flags:LameGlobalFlags
    private val bytes=ByteArray(16384)
    private val left=IntArray(4096)
    private val right=IntArray(4096)
    init {
        val gain=GainAnalysis()
        val bits=BitStream()
        val presets=Presets()
        val tables=QuantizePVT()
        val quant=Quantize()
        val tag=VBRTag()
        val version=Version()
        val id=ID3Tag()
        val decoder=MPGLib()
        val reservoir=Reservoir()
        val huffman=Takehiro()
        lame.setModules(gain,bits,presets,tables,quant,tag,version,id,decoder)
        bits.setModules(gain,decoder,version,tag)
        id.setModules(bits,version)
        presets.setModules(lame)
        quant.setModules(bits,reservoir,tables,huffman)
        tables.setModules(huffman,reservoir,lame.enc.psy)
        reservoir.setModules(bits)
        huffman.setModules(tables)
        tag.setModules(lame,bits,version)
        flags=lame.lame_init()
        id.id3tag_init(flags)
        flags.num_channels=2
        flags.in_samplerate=rate
        flags.out_samplerate=rate
        flags.brate=192
        flags.quality=3
        flags.bWriteVbrTag=false
        check(lame.lame_init_params(flags)==0) { "MP3 encoder initialization failed" }
    }
    private fun write(n:Int) {
        check(n>=0) { "MP3 encoder error $n" }
        out.write(bytes,0,n)
    }
    fun encode(data:FloatArray,n:Int,scale:Double) {
        fun pcm(x:Float)=((x*scale).coerceIn(-1.0,1.0)*Int.MAX_VALUE).toInt()
        for(i in 0 until n) { left[i]=pcm(data[2*i]); right[i]=pcm(data[2*i+1]) }
        write(lame.lame_encode_buffer_int(flags,left,right,n,bytes,0,bytes.size))
    }
    override fun close() {
        try { write(lame.lame_encode_flush(flags,bytes,0,bytes.size)) }
        finally { lame.lame_close(flags) }
    }
}
