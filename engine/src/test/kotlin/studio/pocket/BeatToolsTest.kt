package studio.pocket

import kotlin.test.*

class BeatToolsTest {
    @Test fun endingAndRoll() {
        val hit=Strike(91,63,2,-12,16)
        val original=Pattern(size=7,swing=25).put(2,6,hit).put(2,7,hit).put(0,0,hit)
        val varied=original.variation()
        assertEquals(hit.copy(repeats=4),varied.lanes[2][6])
        assertEquals(hit,varied.lanes[2][7])
        assertEquals(hit,original.lanes[2][6])
        assertEquals(original.lanes[0],varied.lanes[0])
        assertEquals(25,varied.swing)
        assertEquals(2,varied.variation().lanes[2][6]?.repeats)
        val roll=Pattern(size=1).hatRoll(0,8,4)
        assertEquals(8,Rack(listOf(roll)).triggers().size)
        assertFails { original.hatRoll(7,4) }
    }
    @Test fun padRecording() {
        assertEquals(120,padVelocity(120,0f))
        assertEquals(30,padVelocity(120,1f))
        val notes=listOf(Note(231,120,36),Note(479,120,38))
        val track=performanceTrack(notes,factory(Instrument.VOLT).values.first(),0,STEP,30)
        assertEquals(listOf(312,480),track.clips.first().notes!!.map { it.tick })
        assertEquals(notes.first(),notes.first().groove(0,50))
        assertTrue(Note(MAX_TICK-60,60,42).groove(60,50).end<=MAX_TICK)
    }
}
