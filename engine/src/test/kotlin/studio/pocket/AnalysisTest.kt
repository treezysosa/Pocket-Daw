package studio.pocket

import kotlin.math.*
import kotlin.test.*

class AnalysisTest {
    private fun signal(rate:Int,hz:Double,gain:Double=.1,phase:Double=0.0,right:Double=1.0)=
        FloatArray(rate*2) { (sin(2*PI*hz*(it/2)/rate+phase)*gain*(if(it%2==1) right else 1.0)).toFloat() }

    @Test fun calibratedStereo() {
        for(rate in listOf(44100,48000,96000)) {
            val a=Analyzer(rate)
            val tone=signal(rate,1000.0)
            repeat(5) { a.feed(tone) }
            val r=a.read()
            for(v in listOf(r.integrated,r.momentary,r.shortTerm,r.maximum))
                assertEquals(-20.0,v,.12)
            assertEquals(1.0,r.correlation,.0001)
            assertEquals(0.0,r.balance,.0001)
            assertEquals(0.0,r.range,.1)
            assertEquals(1000.0,r.hz,1.0)
            assertEquals(round(1000.0*4096/rate).toInt(),r.bins.indices.maxBy { r.bins[it] })
        }
    }
    @Test fun intersampleAndStereo() {
        val a=Analyzer(48000)
        a.feed(signal(48000,12000.0,1.1,PI/4,-1.0))
        val r=a.read()
        assertEquals(-1.0,r.correlation,.001)
        assertTrue(r.maximum in .6..1.8)
        assertTrue(r.left.all { abs(it)<.8 })
        assertEquals(0.0,r.hz)
        val b=Analyzer(48000)
        b.feed(signal(48000,440.0,right=0.0))
        assertEquals(440.0,b.read(8192,1).hz,.2)
        assertEquals(-1.0,b.read().balance,.001)
    }
    @Test fun gates() {
        val a=Analyzer(48000)
        assertTrue(a.read().integrated < -100)
        val quiet=signal(48000,1000.0,.025)
        repeat(6) { a.feed(quiet) }
        val loud=signal(48000,1000.0)
        repeat(6) { a.feed(loud) }
        assertEquals(12.04,a.read().range,.15)
        repeat(4) { a.feed(FloatArray(96000)) }
        assertTrue(a.read().shortTerm < -100)
        assertTrue(a.read().integrated in -24.0..-19.9)
    }
    @Test fun chains() {
        assertEquals(10,masteringPresets.keys.map { Strip().mastered(it) }.distinct().size)
        for(name in masteringPresets.keys) {
            val strip=Strip().mastered(name)
            assertEquals(2,strip.effects.inserts.last().id)
            assertEquals(strip,SongLayout().withStrip(MASTER,strip).strip(MASTER))
        }
    }
}
