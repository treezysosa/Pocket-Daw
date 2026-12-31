package studio.pocket

import kotlin.test.*

class KeyboardToolsTest {
    private val major=scales.getValue("Major")

    @Test fun rootSnapAndMidiLimits() {
        assertEquals(60,nearestScaleKey(61,0,major))
        assertEquals(62,nearestScaleKey(62,0,major))
        assertEquals(1,nearestScaleKey(0,1,"0"))
        assertEquals(120,nearestScaleKey(127,0,"0"))
        assertNull(nearestScaleKey(60,0,""))
    }

    @Test fun scaleShapesFollowDegrees() {
        assertEquals(listOf(62,65,69,72),voicing(62,"Scale seventh",0,major,true,0,false))
        assertEquals(listOf(60,64,67,71,74),voicing(60,"Scale ninth",0,major,true,0,false))
        assertTrue(voicing(61,"Scale ninth",0,major,false,0,false).isEmpty())
    }

    @Test fun cyclesStayInRangeAndAvoidRepeatedEndpoints() {
        val keys=listOf(60,64,67)
        assertEquals(keys,arpCycle(keys,ArpOrder.UP,1))
        assertEquals(keys.reversed(),arpCycle(keys,ArpOrder.DOWN,1))
        assertEquals(keys+64,arpCycle(keys,ArpOrder.BOUNCE,1))
        assertEquals(listOf(60,67,64),arpCycle(keys,ArpOrder.OUTSIDE,1))
        assertEquals(listOf(108,120),arpCycle(listOf(108,120),ArpOrder.UP,3))
        assertEquals(listOf(127),arpCycle(listOf(127),ArpOrder.BOUNCE,3))
        assertFails { arpCycle(keys,ArpOrder.UP,4) }
    }
}
