package studio.pocket

import java.io.*
import java.nio.file.Files
import kotlin.test.*

class ProjectsTest {
    private val dir = Files.createTempDirectory("studio").toFile()
    private val store = ProjectStore(dir)
    private val p = Project("夜 · Session", 148, 3, 45, true)

    @AfterTest fun clean() { dir.deleteRecursively() }

    @Test fun resumeAndRecover() {
        val copy = p.duplicate("Copy")
        store.save(listOf(p, copy))
        File(dir, "pending").writeText("partial")
        assertEquals(listOf(p, copy), ProjectStore(dir).load())
        store.save(listOf(copy))
        File(dir, "projects").writeText("corrupt")
        val restart = ProjectStore(dir)
        assertEquals(listOf(p, copy), restart.load())
        assertTrue(restart.recovered)
        restart.save(listOf(p))
        assertEquals(listOf(p), ProjectStore(dir).load())
    }

    @Test fun failedSaveLeavesOriginal() {
        store.save(listOf(p))
        File(dir, "pending").mkdir()
        assertFails { store.save(listOf(Project())) }
        assertEquals(listOf(p), store.load())
        assertFails { store.save(listOf(p, p)) }
    }

    @Test fun portableMediaAndRelink() {
        val data = ByteArray(70000) { it.toByte() }
        val song = store.attach(p, "voice.wav", data.inputStream())
        val archive = ByteArrayOutputStream()
        store.export(song, archive)
        val other = ProjectStore(File(dir, "second"))
        val loaded = other.importProject(archive.toByteArray().inputStream())
        assertNotEquals(song.id, loaded.id)
        assertEquals(song, loaded.copy(id = song.id))
        val asset = loaded.assets.single()
        val file = File(dir, "second/media/" + asset.hash)
        assertContentEquals(data, file.readBytes())
        file.delete()
        assertFalse(other.available(asset))
        assertFails { other.attach(loaded, "", "wrong".byteInputStream(), asset) }
        other.attach(loaded, "", data.inputStream(), asset)
        assertTrue(other.available(asset))
        assertFails { other.importProject(archive.toByteArray().copyOf(100).inputStream()) }
    }

    @Test fun rejectInvalidMetadata() {
        assertFails { Asset("x", "../bad") }
        assertFails { p.copy(beats = 0) }
        assertFails { p.copy(name = " ") }
        assertFails { store.importProject("not a project".byteInputStream()) }
    }
}
