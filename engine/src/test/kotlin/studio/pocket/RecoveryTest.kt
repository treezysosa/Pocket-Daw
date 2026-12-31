package studio.pocket

import java.io.*
import java.nio.file.Files
import java.util.zip.*
import kotlin.test.*

class RecoveryTest {
    private val dir=Files.createTempDirectory("recovery").toFile()
    private val store=ProjectStore(dir)
    private val song=Project()
    @AfterTest fun cleanup() { dir.deleteRecursively() }

    @Test fun unchangedSaveRepairsBackupAndPreservesGoodHistory() {
        val backup=File(dir,"previous")
        val index=File(dir,"projects")
        store.save(listOf(song))
        val next=song.copy(bpm=141)
        store.save(listOf(next))
        store.save(listOf(next))
        index.writeText("broken")
        assertEquals(song,ProjectStore(dir).load().single())
        val restarted=ProjectStore(dir)
        restarted.load()
        restarted.save(listOf(next))
        backup.delete()
        restarted.save(listOf(next))
        assertContentEquals(index.readBytes(),backup.readBytes())
        backup.writeText("truncated")
        restarted.save(listOf(next))
        index.delete()
        assertEquals(next,ProjectStore(dir).load().single())
    }

    @Test fun detectSameLengthDamageAndRelink() {
        val p=store.attach(song,"Take.wav","original".byteInputStream())
        val asset=p.assets.single()
        val file=store.mediaFile(asset)
        assertTrue(store.damagedMedia(p).isEmpty())
        file.writeText("modified")
        assertEquals(setOf(asset),store.damagedMedia(p))
        assertFails { store.attach(p,"","bad".byteInputStream(),asset) }
        assertEquals("modified",file.readText())
        file.delete()
        assertEquals(setOf(asset),store.damagedMedia(p))
        store.attach(p,"","original".byteInputStream(),asset)
        assertTrue(store.damagedMedia(p).isEmpty())
    }

    @Test fun lateArchiveErrorLeavesMediaUnchanged() {
        val p=store.attach(song,"A","first".byteInputStream())
        val full=store.attach(p,"B","second".byteInputStream())
        val bytes=ByteArrayOutputStream()
        store.export(full,bytes)
        val broken=ByteArrayOutputStream()
        ZipOutputStream(broken).use { out ->
            ZipInputStream(bytes.toByteArray().inputStream()).use { input ->
                repeat(2) {
                    out.putNextEntry(ZipEntry(input.nextEntry.name))
                    input.copyTo(out)
                    out.closeEntry()
                }
            }
        }
        val target=ProjectStore(File(dir,"target"))
        assertFails { target.importProject(broken.toByteArray().inputStream()) }
        assertTrue(target.media.listFiles()!!.isEmpty())
    }
}
