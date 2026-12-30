package studio.pocket

import java.nio.file.Files
import kotlin.test.*

class QuickTrackTest {
    @Test fun appendWithoutReplacing() {
        val song=SongLayout()
        val notes=listOf(Note(STEP,STEP+1,60,90))
        val next=song.appendMidi(notes)
        assertEquals(song.tracks,next.tracks.dropLast(1))
        assertEquals(3,next.tracks.last().clips.single().length)
        assertEquals(notes,next.tracks.last().clips.single().notes)
        assertFails { song.appendMidi(emptyList()) }
        assertFails { SongLayout(List(64){Track("Full",0)}).appendLane("Extra") }
    }
    @Test fun audioAtOrigin() {
        val dir=Files.createTempDirectory("quick").toFile()
        try {
            val store=ProjectStore(dir)
            val data=wavHeader(MixOptions(bits=16),48000)+ByteArray(192000)
            val p=store.appendWave(Project(),"Take.wav",data.inputStream())
            val clip=p.arrangement.tracks.last().clips.single()
            assertEquals(8,clip.length)
            assertEquals(p.assets.single().hash,clip.source)
            assertFails { store.appendWave(p,"Bad.wav",byteArrayOf(1).inputStream()) }
        } finally { dir.deleteRecursively() }
    }
}
