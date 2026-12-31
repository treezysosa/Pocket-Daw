package studio.pocket

import kotlin.test.*

class AdaptiveBufferTest {
    private val policy=BufferPolicy(PlaybackMode.ADAPTIVE)
    private fun poll(size:Int=512,xruns:Int=0,load:Int=250,late:Int=0)=
        policy.request(128,768,size,xruns,load,late)

    @Test fun quietWindowsReduceOneBurstAtATime() {
        repeat(20) { assertNull(poll()) }
        assertEquals(384,poll())
        repeat(19) { assertNull(poll(384)) }
        assertEquals(256,poll(384))
        repeat(25) { assertNull(poll(256)) }
        assertEquals(256,poll(128))
    }

    @Test fun underrunPreventsShrinkingForRemainingSession() {
        assertNull(poll(xruns=2))
        assertEquals(640,poll(xruns=3))
        repeat(40) { assertNull(poll(640,3)) }
        assertEquals(768,poll(720,4))
        assertNull(poll(768,5))
    }

    @Test fun sustainedOverloadAndShortSpikes() {
        repeat(20) { assertNull(poll()) }
        assertNull(poll(load=800,late=1))
        assertNull(poll(late=1))
        assertNull(poll(load=900,late=2))
        assertEquals(640,poll(load=810,late=3))
        assertNull(poll(load=-1))
    }
}
