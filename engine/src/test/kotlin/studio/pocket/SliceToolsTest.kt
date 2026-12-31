package studio.pocket

import kotlin.test.*

class SliceToolsTest {
    @Test fun divisionsKeepEveryFrame() {
        assertEquals(listOf(2,5,7),equalCuts(10,4))
        assertEquals((1..63).toList(),equalCuts(64,64))
        assertFails { equalCuts(7,8) }
        assertFails { equalCuts(128,65) }
    }

    @Test fun quietBoundariesRespectStereoAndSpacing() {
        val data=ShortArray(400) { 10000 }
        for(i in 99..100) data[2*i]=0
        for(i in 105..108) { data[2*i]=0; data[2*i+1]=0 }
        val original=data.copyOf()
        val pcm=AudioBuffer(48000,2,data)
        assertEquals(listOf(106),pcm.quietCuts(listOf(100)))
        val tight=listOf(1,99,100,101,199)
        assertEquals(listOf(1,99,100,106,199),pcm.quietCuts(tight))
        assertEquals(tight,AudioBuffer(48000,1,ShortArray(200)).quietCuts(tight))
        assertContentEquals(original,data)
        assertFails { pcm.quietCuts(listOf(100,100)) }
    }

    @Test fun fitChecksDurationAndFinalBuffer() {
        val pcm=AudioBuffer(44100,1,ShortArray(88200))
        assertEquals(22050,pcm.fitBeats(0,88200,120,1))
        assertEquals(86049,pcm.fitBeats(100,50100,123,4))
        assertNull(pcm.fitBeats(0,100,120,1))
        val full=AudioBuffer(48000,2,ShortArray(4194304))
        assertNull(full.fitBeats(0,12000,120,1))
    }
}
