package studio.pocket

import java.io.*
import java.nio.file.Files
import java.util.zip.CRC32
import kotlin.test.*

class PlaylistTest {
    private val dir = Files.createTempDirectory("song").toFile()
    private val store = ProjectStore(dir)
    @AfterTest fun clean() { dir.deleteRecursively() }

    @Test fun splitMoveAndArchive() {
        val asset = store.attach(Project(), "sample.wav", "audio".byteInputStream())
        val clip = Clip(8, 16, asset.assets.single().hash, reverse = true, loop = true)
        val parts = clip.split(13)
        assertTrue(parts.first().joins(parts.last()))
        assertEquals(5, parts.last().offset)
        val song = SongLayout(listOf(Track("Audio", 2, parts), Track("Keys", 1, listOf(Clip(0, 32)))),
            mapOf(4 to "Verse")).move(0, 1, 1, 24)
        assertEquals(24, song.tracks[1].clips.last().start)
        assertEquals(1, song.tracks[0].clips.size)
        val project = asset.copy(arrangement = song)
        store.save(listOf(project))
        assertEquals(project, store.load().single())
        val bytes = ByteArrayOutputStream()
        store.export(project, bytes)
        assertEquals(song, store.importProject(bytes.toByteArray().inputStream()).arrangement)
        assertFails { clip.split(clip.end) }
        assertFails { clip.copy(start = END) }
    }

    @Test fun versionOneMigration() {
        val p = Project("Legacy", 99, 5, 30, true)
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use {
            it.writeUTF("PSDAW")
            it.writeInt(1)
            it.writeInt(1)
            it.writeUTF(p.id)
            it.writeUTF(p.name)
            it.writeInt(99)
            it.writeInt(5)
            it.writeInt(30)
            it.writeBoolean(true)
            it.writeInt(0)
            it.writeLong(CRC32().apply { update(bytes.toByteArray()) }.value)
        }
        File(dir, "projects").writeBytes(bytes.toByteArray())
        assertEquals(p, store.load().single())
        store.save(listOf(p))
        assertEquals(p, store.load().single())
    }

    @Test fun waveReader() {
        val file = File(dir, "audio")
        val buffer = java.nio.ByteBuffer.allocate(44 + 96000).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        buffer.put("RIFF".toByteArray()).putInt(96036).put("WAVEfmt ".toByteArray()).putInt(16)
            .putShort(1).putShort(1).putInt(48000).putInt(96000).putShort(2).putShort(16)
            .put("data".toByteArray()).putInt(96000)
        file.writeBytes(buffer.array())
        assertEquals(8, Wave.inspect(file).steps(120))
        file.writeBytes(buffer.array().copyOf(100))
        assertFails { Wave.inspect(file) }
    }
}
