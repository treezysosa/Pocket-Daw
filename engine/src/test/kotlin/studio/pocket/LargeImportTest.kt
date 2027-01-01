package studio.pocket

import java.io.*
import java.nio.file.Files
import kotlin.test.*

class LargeImportTest {
    @Test fun longWaveOnTimeline() {
        val root=Files.createTempDirectory("longWav").toFile()
        try {
            val store=ProjectStore(root)
            val file=File(root,"long.wav")
            RandomAccessFile(file,"rw").use {
                it.setLength(65L*1024*1024+44)
                finishWave(it,2)
            }
            val p=file.inputStream().use { store.appendWave(Project(),file.name,it) }
            store.save(listOf(p))
            val loaded=store.load().first()
            val media=store.mediaFile(loaded.assets.single())
            assertEquals(65*1024*1024,Wave.inspect(media).bytes)
            assertEquals(loaded.assets.single().hash,loaded.arrangement.tracks.last().clips.single().source)
        } finally { root.deleteRecursively() }
    }

    @Test fun denseMidiRoundTrip() {
        val notes=List(10000) { Note(it*120,90,60) }
        val out=ByteArrayOutputStream()
        Midi.write(out,notes,120,4,0)
        assertEquals(notes,Midi.read(out.toByteArray().inputStream()))
    }

    @Test fun longTrackWithoutProviderLength() {
        val out=ByteArrayOutputStream()
        val size=9*1024*1024
        DataOutputStream(out).apply {
            writeBytes("MThd"); writeInt(6); writeShort(0); writeShort(1); writeShort(960)
            writeBytes("MTrk"); writeInt(size+19)
            write(byteArrayOf(0,-1,1,-124,-64,-128,0))
            write(ByteArray(size))
            write(byteArrayOf(0,-112,60,96,120,-128,60,0,0,-1,47,0))
        }
        val bytes=out.toByteArray()
        val stream=object:ByteArrayInputStream(bytes) { override fun available()=0 }
        assertEquals(listOf(Note(0,120,60)),Midi.read(stream))
        assertFails { Midi.read(ByteArrayInputStream(bytes,0,bytes.size-20)) }
    }
}
