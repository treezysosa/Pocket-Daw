package studio.pocket

import kotlin.test.*

class VocalGuideTest {
    @Test fun guideFollowsSelectedScale() {
        assertEquals(VocalPitch(69,69,0), vocalPitch(440f,4095))
        assertEquals(VocalPitch(69,69,-32), vocalPitch(432f,4095))
        assertEquals(VocalPitch(69,69,31), vocalPitch(448f,4095))
        assertEquals(VocalPitch(69,68,100), vocalPitch(440f,(1 shl 8) or (1 shl 10)))
        assertEquals(VocalPitch(71,72,-100), vocalPitch(493.883f,1))
    }

    @Test fun rejectsMissingPitchAndEmptyScale() {
        for(hz in listOf(0f,Float.NaN,Float.POSITIVE_INFINITY,30f)) assertNull(vocalPitch(hz,4095))
        assertNull(vocalPitch(440f,0))
    }
}
