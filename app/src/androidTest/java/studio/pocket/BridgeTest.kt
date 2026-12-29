package studio.pocket

import org.junit.Assert.assertEquals
import org.junit.Test
import androidx.test.platform.app.InstrumentationRegistry
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files

class BridgeTest {
    @Test fun outputProcessesBuffers() {
        try {
            NativeEngine.clearSong()
            NativeEngine.clip(0, 16, 0, -1, 1, 60, 8000, 0, false, false, false)
            check(NativeEngine.start(120) > 0)
            repeat(100) {
                if (NativeEngine.callbackCount() >= 3) {
                    check(NativeEngine.info(0) > 0)
                    NativeEngine.pause(true)
                    Thread.sleep(100)
                    val held = NativeEngine.position()
                    Thread.sleep(100)
                    check(held > 0 && held == NativeEngine.position())
                    NativeEngine.pause(false)
                    Thread.sleep(250)
                    check(NativeEngine.position() > held)
                    return
                }
                Thread.sleep(20)
            }
            error("No sustained Android output callbacks")
        } finally {
            NativeEngine.stop()
        }
    }

    @Test fun archivedWavReachesOutput() {
        val cache = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        val dir = Files.createTempDirectory(cache.toPath(), "wave").toFile()
        try {
            val store = ProjectStore(dir)
            val data = ByteBuffer.allocate(44 + 96000).order(ByteOrder.LITTLE_ENDIAN)
            data.put("RIFF".toByteArray()).putInt(96036).put("WAVEfmt ".toByteArray()).putInt(16)
                .putShort(1).putShort(1).putInt(48000).putInt(96000).putShort(2).putShort(16)
                .put("data".toByteArray()).putInt(96000)
            repeat(48000) { data.putShort((8192 * kotlin.math.sin(it * Math.PI / 48)).toInt().toShort()) }
            val p = store.attach(Project(), "test.wav", data.array().inputStream())
            val source = p.assets.single().hash
            val original = Clip(0, 8, source, gain = 100)
            val track = Track("Wave", 1, original.split(4), gain = 100)
            val song = p.copy(arrangement = SongLayout(listOf(track), mapOf(0 to "Intro")))
            val archive = java.io.ByteArrayOutputStream()
            store.export(song, archive)
            val imported = store.importProject(archive.toByteArray().inputStream())
            store.prepare(imported)
            NativeEngine.configure(4, 0)
            check(NativeEngine.start(120) > 0)
            repeat(100) {
                if (NativeEngine.info(3) in 2480..2501) return
                Thread.sleep(20)
            }
            error("Expected a -12 dBFS test signal. Peak was ${NativeEngine.info(3)} / 10000")
        } finally {
            NativeEngine.stop()
            NativeEngine.configure(4, 100)
            dir.deleteRecursively()
        }
    }

    @Test fun importedMidiReachesCallback() {
        val cache = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        val dir = Files.createTempDirectory(cache.toPath(), "midi").toFile()
        try {
            val store = ProjectStore(dir)
            val bytes = java.io.ByteArrayOutputStream()
            Midi.write(bytes, listOf(Note(0, 1920, 69, 127)), 120, 4, 1)
            val clip = Clip(0, 16, gain = 100).withNotes(Midi.read(bytes.toByteArray().inputStream()))
            store.prepare(Project(arrangement = SongLayout(listOf(Track("Keys", 0, listOf(clip), gain = 100)))))
            NativeEngine.configure(4, 0)
            check(NativeEngine.start(120) > 0)
            repeat(100) {
                if (NativeEngine.info(3) in 2570..2601) return
                Thread.sleep(20)
            }
            error("Piano roll output did not reach the expected peak")
        } finally {
            NativeEngine.stop()
            NativeEngine.configure(4, 100)
            dir.deleteRecursively()
        }
    }

    @Test fun liveRackReachesOutput() {
        try {
            NativeEngine.clearSong()
            NativeEngine.configure(4, 0)
            check(NativeEngine.start(120) > 0)
            Thread.sleep(150)
            assertEquals(0, NativeEngine.info(3))
            val rack = Rack(patterns = listOf(Pattern(1).put(0, 0, Strike())))
            rack.publish()
            repeat(100) {
                if (NativeEngine.info(3) > 1500) return
                Thread.sleep(20)
            }
            error("Live rack did not reach the output")
        } finally {
            NativeEngine.stop()
            NativeEngine.clearSong()
            NativeEngine.configure(4, 100)
        }
    }

    @Test fun nativeTiming() {
        assertEquals(88200L, NativeEngine.frameAtTick(3840, 120, 44100))
    }
}
