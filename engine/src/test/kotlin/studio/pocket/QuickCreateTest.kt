package studio.pocket

import kotlin.test.*

class QuickCreateTest {
    @Test fun beatsPreserveWork() {
        for (style in beatStarters) {
            val (first, id) = Rack(bypass=true).addStarter(0, style)!!
            assertEquals(0, id)
            assertTrue(first.triggers().isNotEmpty())
            assertFalse(first.bypass)
            val (next, second) = first.addStarter(0, style)!!
            assertEquals(1, second)
            assertEquals(first.patterns.first(), next.patterns.first())
            assertEquals(listOf(0,1), next.chain)
        }
        val hidden = Pattern().put(1,100,Strike())
        assertEquals(hidden, Rack(listOf(hidden)).addStarter(0,Session.HIP)!!.first.patterns.first())
        assertNull(Rack(chain=List(32){0}).addStarter(0,Session.HIP))
        assertNull(Rack(List(16){hidden}).addStarter(0,Session.HIP))
    }

    @Test fun completeChordsOnly() {
        val note = Note(240,480,60,80,2)
        fun add(n: Note, shape: String, notes: List<Note> = listOf(n)) =
            chordAdditions(notes,n,shape,0,"024579B",true)
        assertEquals(listOf(note.copy(key=64),note.copy(key=67)),add(note,"Major"))
        assertTrue(add(note,"Minor").isEmpty())
        assertTrue(add(note.copy(key=127),"Scale triad").isEmpty())
        assertTrue(add(note,"Major",List(NOTE_LIMIT){note}).isEmpty())
        assertTrue(add(note,"Major",listOf(note)+add(note,"Major")).isEmpty())
    }
}
