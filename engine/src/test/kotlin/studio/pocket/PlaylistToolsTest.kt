package studio.pocket

import kotlin.test.*

class PlaylistToolsTest {
    private val a=SongLayout(listOf(Track("A",0,listOf(Clip(2,4),Clip(26,2))),Track("B",1,listOf(Clip(8,4)))))
    private val refs=setOf(ClipRef(0,0),ClipRef(1,0))
    @Test fun spansAndBounds() {
        val copy=a.editClips(refs,GroupEdit.DUPLICATE)!!
        assertEquals(listOf(12,18),copy.tracks.map { it.clips.last().start })
        assertEquals(2,a.tracks[0].clips.size)
        assertNull(a.editClips(refs,GroupEdit.MOVE,-3))
        assertNull(a.editClips(refs,GroupEdit.MOVE,END))
        assertEquals(listOf(0,6),a.editClips(refs,GroupEdit.MOVE,-2)!!.tracks.map { it.clips.first().start })
        assertEquals(listOf(1,0),a.editClips(refs,GroupEdit.DELETE)!!.tracks.map { it.clips.size })
        assertTrue(a.editClips(refs,GroupEdit.MUTE)!!.tracks.all { it.clips.first().muted })
        assertEquals(1,Clip(1,4).resizeBy(-8).length)
        assertEquals(END,Clip(END-8,4).resizeBy(20).end)
    }
    @Test fun waveformPhase() {
        val map=SampleMap(floatArrayOf(.9f,.2f,.4f,.6f),emptyList(),.5,null,null)
        val clip=Clip(4,12,offset=1)
        assertEquals(.2f,map.clipPeak(clip,0.0,1.0,120))
        assertEquals(.4f,map.clipPeak(clip.copy(reverse=true),0.0,1.0,120))
        assertEquals(0f,map.clipPeak(clip,3.0,4.0,120))
        assertEquals(.9f,map.clipPeak(clip.copy(loop=true),2.0,4.0,120))
    }
}
