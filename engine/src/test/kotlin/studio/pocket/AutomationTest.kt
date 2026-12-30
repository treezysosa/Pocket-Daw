package studio.pocket

import java.io.File
import java.nio.ByteBuffer
import java.nio.file.Files
import java.util.zip.CRC32
import kotlin.test.*

class AutomationTest {
    private val lane=Lane(0,0,listOf(Knot(0,0),Knot(960,100)))
    @Test fun interpolation() {
        val expected=listOf(25,16,0,6)
        Curve.entries.forEachIndexed { i,c ->
            val l=lane.replace(0,0,listOf(Knot(0,0,c)))
            assertEquals(expected[i],l.at(240,90))
            assertEquals(100,l.at(970,90))
        }
        assertFails { lane.copy(points=lane.points.reversed()) }
        assertEquals(64,Lane(MASTER,CC_BASE+74,listOf(Knot(0,0),Knot(960,127))).at(480,0))
        assertFails { Lane(MASTER,CC_BASE+120) }
        assertFails { lane.copy(points=listOf(Knot(0,151))) }
    }
    @Test fun rides() {
        for(mode in Ride.entries) {
            val pass=Pass(lane,mode,90)
            pass.sample(0)
            pass.sample(240,75)
            pass.release(480)
            pass.sample(720)
            assertEquals(if(mode==Ride.Write) 90 else 0,pass.lane.at(0,0))
            assertEquals(if(mode==Ride.Read) 25 else 75,pass.lane.at(240,0))
            assertEquals(if(mode==Ride.Touch || mode==Ride.Read) 50 else 75,pass.lane.at(480,0))
            assertEquals(100,pass.lane.at(960,0))
        }
    }
    @Test fun channelAndStorage() {
        val root=Files.createTempDirectory("lanes").toFile()
        try {
            val store=ProjectStore(root)
            val p=Project()
            store.save(listOf(p))
            val file=File(root,"projects")
            val old=file.readBytes().let { it.copyOf(it.size-12) }
            ByteBuffer.wrap(old).putInt(7,8)
            file.writeBytes(old+ByteBuffer.allocate(8).putLong(CRC32().apply { update(old) }.value).array())
            assertEquals(p,store.load().single())
            val song=SongLayout().withLane(lane).withLane(lane.copy(channel=MASTER))
            val moved=song.reorder(listOf(1,0,2))
            assertEquals(listOf(1,MASTER),moved.automation.map { it.channel })
            assertEquals(MASTER,moved.reorder(listOf(0,2)).automation.single().channel)
            store.save(listOf(p.copy(arrangement=moved)))
            assertEquals(moved,store.load().single().arrangement)
        } finally { root.deleteRecursively() }
    }
}
