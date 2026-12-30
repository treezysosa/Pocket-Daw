package studio.pocket

import java.nio.file.Files
import kotlin.test.*

class RecordingTest {
    @Test fun punchLoopCompensateAndRestore() {
        val root=Files.createTempDirectory("record").toFile()
        try {
            val store=ProjectStore(root)
            val plan=TakePlan(120,4,2,1,1,1,2,10)
            assertEquals(192480L,plan.first)
            val writer=TakeWriter(root,plan,1000000)
            var frame=0L
            writer.use {
                while(!it.full) {
                    it.append(ShortArray(1024) { i -> (frame+i/2).toInt().toShort() },1024,frame)
                    frame+=512
                }
            }
            assertEquals(2,writer.files.size)
            writer.files.forEachIndexed { index,f ->
                assertEquals(384000,Wave.inspect(f).bytes)
                val first=f.inputStream().use { it.skip(44); it.read() or (it.read() shl 8) }
                assertEquals(((plan.first+index*plan.length).toInt() and 65535),first)
            }
            val p=store.addTakes(Project(),0,plan,writer.files)
            val t=p.arrangement.tracks.first()
            assertEquals(listOf(true,false),t.clips.map { it.muted })
            assertEquals(listOf(false,true),t.chooseTake(0).clips.map { it.muted })
            assertTrue(t.clips.all { it.start==16 && it.length==16 })
            store.save(listOf(p))
            assertEquals(p,ProjectStore(root).load().single())
            assertFails { TakeWriter(root,plan,1000) }
        } finally { root.deleteRecursively() }
    }
    @Test fun recoverInterruptedHeader() {
        val root=Files.createTempDirectory("recovery").toFile()
        try {
            val dir=java.io.File(root,"record-interrupted")
            dir.mkdirs()
            java.io.File(dir,"format").writeText("1,3")
            val wav=java.io.File(dir,"take-1.wav")
            wav.writeBytes(ByteArray(44)+byteArrayOf(10,25,55,43,64))
            val store=ProjectStore(root)
            val resumed=pendingAudio(root).single().recover(store,Project(),0)
            val file=store.mediaFile(resumed.assets.single())
            assertEquals(4,Wave.inspect(file).bytes)
            assertEquals(listOf<Byte>(10,25,55,43),file.readBytes().drop(44))
            assertEquals(48,resumed.arrangement.tracks.first().clips.single().start)
        } finally { root.deleteRecursively() }
    }
}
