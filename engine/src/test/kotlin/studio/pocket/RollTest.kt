package studio.pocket

import java.io.*
import java.nio.file.Files
import kotlin.test.*

class RollTest {
    @Test fun allPitchesAndExpression() {
        val input = (0..127).map { Note(it * 160, 480, it, it % 127 + 1, it % 16,
            it * 128 - 8192, it, 127 - it) }
        for (format in 0..1) {
            val bytes = ByteArrayOutputStream()
            Midi.write(bytes, input, 123, 3, format)
            assertEquals(input, Midi.read(bytes.toByteArray().inputStream()))
            assertFails { Midi.read(bytes.toByteArray().copyOf(32).inputStream()) }
        }
    }

    @Test fun runningStatusAndDivision() {
        val bytes = byteArrayOf(77,84,104,100,0,0,0,6,0,0,0,1,1,-32,
            77,84,114,107,0,0,0,15,0,-112,60,90,0,64,80,-125,96,60,0,0,64,0,0)
        val file = bytes.copyOf(bytes.size + 3)
        file[21] = 18
        file[file.size - 3] = -1
        file[file.size - 2] = 47
        assertEquals(listOf(Note(0,960,60,90), Note(0,960,64,80)), Midi.read(file.inputStream()))
    }

    @Test fun pitchAndTiming() {
        assertTrue(inScale(60, 0, scales.getValue("Major")))
        assertFalse(inScale(61, 0, scales.getValue("Major")))
        assertTrue(inScale(58, 10, scales.getValue("Natural minor")))
        assertEquals(320, Note(299, 40, 72).quantize(320).tick)
        assertTrue(audition(Note(0, 90, 69)).any { it > 0 })
    }

    @Test fun savedNotesAndTrim() {
        val c = Clip(0, 16, steps = 17)
        assertEquals(listOf(0, 960), c.rollNotes().map { it.tick })
        val clip = c.withNotes(listOf(Note(800, 480, 72, 84, 3, 99, 42, 8)))
        val parts = clip.split(4)
        assertEquals(160, parts.first().rollNotes().single().duration)
        assertEquals(320, parts.last().rollNotes().single().duration)
        val dir = Files.createTempDirectory("roll").toFile()
        try {
            val p = Project(arrangement = SongLayout(listOf(Track("Keys", 0, parts))))
            val store = ProjectStore(dir)
            store.save(listOf(p))
            assertEquals(p, store.load().single())
        } finally { dir.deleteRecursively() }
    }
}
