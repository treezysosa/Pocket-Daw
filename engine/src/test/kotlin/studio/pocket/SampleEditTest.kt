package studio.pocket

import java.io.File
import java.nio.file.Files
import kotlin.test.*

class SampleEditTest {
    @Test fun chunkedStereoLoad() {
        val f=Files.createTempFile("sample",".wav").toFile()
        try {
            val audio=AudioBuffer(44100,2,ShortArray(8192*3+6) { (it*37).toShort() })
            audio.save(f)
            assertContentEquals(audio.data,AudioBuffer.load(f).data)
        } finally { f.delete() }
    }
    private val pcm=AudioBuffer(48000,2,shortArrayOf(1,-1,2,-2,3,-3,4,-4))
    @Test fun channelPairsAndBoundaries() {
        assertContentEquals(shortArrayOf(4,-4,3,-3,2,-2,1,-1),pcm.edit("Reverse").data)
        assertContentEquals(shortArrayOf(1,-1,4,-4),pcm.splice(1,3,null).data)
        val copy=pcm.section(1,3)
        assertContentEquals(pcm.data,pcm.splice(1,3,copy).data)
        assertContentEquals(shortArrayOf(2,-2,3,-3,1,-1,2,-2,3,-3,4,-4),pcm.splice(0,0,copy).data)
        assertEquals(32767,pcm.edit("Normalize").data[6].toInt())
        assertTrue(pcm.edit("Silence").data.all { it.toInt()==0 })
        assertEquals(0,pcm.edit("Fade in").data.first().toInt())
        assertEquals(0,pcm.edit("Fade out").data.last().toInt())
        assertEquals(-3,pcm.crossfade(copy).data[7].toInt())
        assertEquals(8,pcm.resample(8).frames)
        assertFails { pcm.splice(0,4,null) }
        assertFails { pcm.stretch(30,0,0) }
    }
    @Test fun sourceAndAnalysis() {
        val root=Files.createTempDirectory("edit").toFile()
        try {
            val src=File(root,"dry.wav")
            val dst=File(root,"new.wav")
            AudioBuffer(48000,1,ShortArray(96000) { if(it%24000<240) 20000 else 0 }).save(src)
            val before=src.readBytes()
            val map=analyzeSample(src)
            assertEquals(120,map.bpm)
            assertEquals(listOf(0,2500,5000,7500,10000),map.cuts)
            AudioBuffer.load(src).section(0,48000).edit("Reverse").save(dst)
            assertContentEquals(before,src.readBytes())
            assertEquals(48000,AudioBuffer.load(dst).frames)
            assertEquals(listOf(Warp(23500,24000),Warp(49100,48000)),
                beatMarkers(listOf(23500,49100),96000,48000,120))
        } finally { root.deleteRecursively() }
    }
}
