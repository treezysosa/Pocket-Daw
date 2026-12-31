package studio.pocket

import kotlin.test.*
import kotlin.random.Random

class RollToolsTest {
    private val notes=listOf(Note(STEP,STEP,60),Note(STEP,STEP,64),Note(0,120,67))
    @Test fun groupBoundaries() {
        val all=notes.indices.toSet()
        assertTrue(notes.dragGroup(all,-1,0,false,PPQ){true}.isEmpty())
        assertTrue(notes.dragGroup(all,0,1,false,PPQ){it!=65}.isEmpty())
        assertTrue(notes.dragGroup(all,-120,0,true,PPQ){true}.isEmpty())
        val moved=notes.dragGroup(all,120,2,false,PPQ){true}
        assertEquals(66,moved.getValue(1).key)
        assertEquals(120,moved.getValue(2).tick)
        assertEquals(360,notes.dragGroup(all,120,0,true,PPQ){true}.getValue(0).duration)
    }
    @Test fun expression() {
        assertEquals(listOf(24,24,112),notes.velocityRamp(112,24).map { it.velocity })
        val result=notes.humanized(60,32,480,Random(7))
        assertEquals(result[0].tick,result[1].tick)
        assertTrue(result.all { it.end<=480 && it.velocity in 1..127 })
        assertEquals(notes,notes.humanized(0,0,480))
    }
    @Test fun progressionsStayInScale() {
        val d=progressions.first()
        val scale=scales.getValue("Natural minor")
        val result=progressionNotes(d,57,scale,0,PPQ,4*PPQ)
        assertEquals(12,result.size)
        assertEquals(listOf(57,60,64),result.take(3).map { it.key })
        assertTrue(result.all { inScale(it.key,9,scale) })
        assertTrue(progressionNotes(d,127,scale,0,PPQ,MAX_TICK).isEmpty())
        assertTrue(progressionNotes(d,60,scale,1,PPQ,4*PPQ).isEmpty())
        assertTrue(progressionNotes(d,60,"02479",0,PPQ,MAX_TICK).isEmpty())
    }
}
