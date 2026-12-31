package studio.pocket

import kotlin.math.*
import kotlin.test.*

class LoudnessExportTest {
    @Test fun gainHonorsBothLimits() {
        val target=LoudnessTarget(-16,-2)
        assertEquals(-2.0,target.gainDb(-22.0,0.0))
        assertEquals(24.0,target.gainDb(-60.0,-45.0))
        assertEquals(0.0,target.gainDb(-160.0,-160.0))
        assertEquals(-4.0,target.gainDb(-12.0,-5.0))
        assertFails { MixOptions(normalize=true,loudness=target) }
    }

    @Test fun measuredGainAtBothRates() {
        for(rate in listOf(44100,48000)) {
            val signal=FloatArray(rate*2) { (.05*sin(2*PI*1000*(it/2)/rate)).toFloat() }
            val meter=Analyzer(rate)
            signal.asList().chunked(8192).forEach { meter.feed(it.toFloatArray()) }
            val gain=meter.finishGain(LoudnessTarget(-16,-2))
            val check=Analyzer(rate)
            check.feed(FloatArray(signal.size) { (signal[it]*gain).toFloat() })
            val result=check.read()
            assertEquals(-16.0,result.integrated,.05)
            assertTrue(result.maximum <= -2.0)
        }
    }

    @Test fun shortTransientAtEndIsPeakLimited() {
        val meter=Analyzer(48000)
        meter.feed(floatArrayOf(0f,0f,1f,0f,1f,0f))
        val gain=meter.finishGain(LoudnessTarget(-14,-1))
        assertTrue(gain>0 && gain<10.0.pow(-1.0/20))
        assertEquals(1.0,Analyzer(48000).finishGain(LoudnessTarget()))
    }
}
