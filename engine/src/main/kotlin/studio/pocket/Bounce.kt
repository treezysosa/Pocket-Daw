package studio.pocket

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

// Render before fader and inserts so both remain editable after freezing.
fun ProjectStore.bounce(p: Project, index: Int, temp: File): File {
    val t=p.arrangement.tracks[index]
    val end=t.clips.filterNot { it.muted }.maxOfOrNull { it.end } ?: error("Add an audible clip first")
    val release=t.patch?.get(Param.RELEASE) ?: 0
    val dry=t.copy(gain=100,pan=0,mute=false,solo=false,frozen="")
    NativeEngine.previewMode(true)
    try {
        val synth=p.arrangement.automation.filter { it.channel==index && it.target in 5..8 }.map { it.copy(channel=0) }
        prepare(p.copy(arrangement=SongLayout(listOf(dry),automation=synth+p.arrangement.automation.filter { it.target==TEMPO_LANE })),preview=true,streamClips=true)
        val frames=NativeEngine.mappedFrame(end*STEP.toLong(),p.bpm)+release*48
        require(frames*4+44<=64L*1024*1024) { "Render exceeds 64 MiB. Shorten the arrangement." }
        val size=frames.toInt()*4
        val header=ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray()).putInt(size+36).put("WAVEfmt ".toByteArray()).putInt(16)
            .putShort(1).putShort(2).putInt(48000).putInt(192000).putShort(4).putShort(16)
            .put("data".toByteArray()).putInt(size)
        val pcm=ShortArray(4096)
        val buffer=ByteBuffer.allocate(8192).order(ByteOrder.LITTLE_ENDIAN)
        temp.outputStream().buffered().use { out ->
            out.write(header.array())
            for(frame in 0 until frames.toInt() step 2048) {
                NativeEngine.renderBlock(p.bpm,frame,pcm)
                buffer.asShortBuffer().put(pcm)
                out.write(buffer.array(),0,minOf(buffer.capacity(),size-frame*4))
            }
        }
        return temp
    } finally { NativeEngine.previewMode(false) }
}
