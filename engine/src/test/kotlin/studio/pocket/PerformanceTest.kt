package studio.pocket

import java.nio.file.Files
import kotlin.test.*

class PerformanceTest {
    @Test fun voiceAndLock() {
        fun chord(shape:String,inv:Int=0,open:Boolean=false,lock:Boolean=false) =
            voicing(60,shape,0,"024579B",lock,inv,open)
        assertEquals(listOf(60,64,67),chord("Scale triad"))
        assertEquals(listOf(63,67,72),chord("Minor",1))
        assertEquals(listOf(60,67,76),chord("Major",open=true))
        assertEquals(listOf(60,67),chord("Minor",lock=true))
        assertEquals(7,chord("13").size)
        assertTrue(voicing(127,"13",0,"024579B",false,0,false).all { it<=127 })
    }
    @Test fun fragmentedMidi() {
        val messages=mutableListOf<List<Int>>()
        val parser=MidiStream { s,a,b -> messages.add(listOf(s,a,b)) }
        parser.feed(byteArrayOf(0x93.toByte(),60))
        parser.feed(byteArrayOf(-8,100,60,0,-16,1,2,-9,3,4,-4))
        assertEquals(listOf(listOf(248,0,0),listOf(147,60,100),listOf(147,60,0),listOf(252,0,0)),messages)
    }
    @Test fun saveReopenAndExport() {
        val root=Files.createTempDirectory("live").toFile()
        try {
            val patch=factory(Instrument.FLUX).values.first()
            val notes=listOf(60,64,67).map { Note(202,480,it) }
            val t=performanceTrack(notes,patch,1,STEP)
            val p=Project(arrangement=SongLayout(listOf(t)))
            ProjectStore(root).save(listOf(p))
            val saved=ProjectStore(root).load().first().arrangement.tracks.first()
            assertEquals(t,saved)
            val events=saved.clips.single().rollNotes()
            assertEquals(notes.map { it.copy(tick=STEP) },events)
            val bytes=java.io.ByteArrayOutputStream()
            Midi.write(bytes,events,120,4,1)
            assertEquals(events.map { it.key },Midi.read(bytes.toByteArray().inputStream()).map { it.key }.sorted())
        } finally { root.deleteRecursively() }
    }
}
