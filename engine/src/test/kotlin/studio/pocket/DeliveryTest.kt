package studio.pocket

import java.io.*
import java.nio.*
import kotlin.math.*
import kotlin.test.*

class DeliveryTest {
    @Test fun samplesAndHeader() {
        for(bits in listOf(16,24,32)) {
            val o=MixOptions(bits=bits)
            val bytes=ByteArrayOutputStream()
            bytes.write(wavHeader(o,2))
            Pcm(o).write(bytes,floatArrayOf(-1f,0f,.5f,1.3f),2,1.0)
            val b=ByteBuffer.wrap(bytes.toByteArray()).order(ByteOrder.LITTLE_ENDIAN)
            assertEquals(44+bits/2,b.capacity())
            assertEquals(if(bits==32) 3 else 1,b.getShort(20).toInt())
            when(bits) {
                16->assertEquals(32767,b.getShort(50).toInt())
                24->assertEquals(64,b.get(52).toInt())
                else->assertEquals(1.3f,b.getFloat(56))
            }
        }
    }
    @Test fun multitrackMidi() {
        val t=Track("Chord",1,listOf(Clip(4,4,notes=listOf(Note(0,240,60),Note(0,240,64)))))
        val p=Project(arrangement=SongLayout(listOf(t,t.copy(name="Two"))).withLane(
            Lane(MASTER,TEMPO_LANE,listOf(Knot(0,120),Knot(1920,100)))))
        val bytes=ByteArrayOutputStream()
        Midi.song(bytes,p)
        val data=bytes.toByteArray()
        assertEquals(3,data[11].toInt())
        val n=Midi.read(data.inputStream())
        assertEquals(4,n.size)
        assertTrue(n.all { it.tick==960 })
    }
    @Test fun mp3Signal() {
        val bytes=ByteArrayOutputStream()
        Mp3(bytes,48000).use { encoder ->
            val pcm=FloatArray(8000) { (.2*sin(2*PI*(it/2)*440/48000)).toFloat() }
            repeat(12) { encoder.encode(pcm,4000,1.0) }
        }
        assertTrue(bytes.size() in 23000..27000)
        assertEquals(-1,bytes.toByteArray().first().toInt())
    }
}
