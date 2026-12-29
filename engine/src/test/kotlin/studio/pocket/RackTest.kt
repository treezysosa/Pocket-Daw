package studio.pocket

import java.io.ByteArrayOutputStream
import java.nio.file.Files
import kotlin.test.*

class RackTest {
    @Test fun sizesAndChainBoundaries() {
        for (size in listOf(1, 7, 16, 32, 64, 128)) {
            val p = Pattern(size).put(0, 0, Strike())
            val rack = Rack(listOf(p, Pattern(3)), listOf(0, 1, 0))
            assertEquals(size*2+3, rack.length)
            assertEquals(1 to 0, rack.at(size.toLong()))
            assertEquals(0 to 0, rack.at(rack.length.toLong()))
            assertNull(rack.copy(loop = false).at(rack.length.toLong()))
            assertEquals(listOf(0, (size+3)*STEP), rack.triggers().map { it.note.tick })
        }
        val long = Pattern(128).put(0, 127, Strike())
        assertTrue(Rack(listOf(long.copy(size = 16))).triggers().isEmpty())
        assertEquals(127*STEP, Rack(listOf(long)).triggers().single().note.tick)
        assertFails { Pattern(129) }
        assertFails { Rack(chain = listOf(1)) }
    }

    @Test fun swingPitchTimingAndRoll() {
        val hit = Strike(80, 100, 7, -30, -20, 4)
        val p = Pattern(swing = 25).put(2, 1, hit)
        val r = Rack(listOf(p))
        val expected = listOf(280,340,400,460)
        assertEquals(expected, r.triggers().map { it.note.tick })
        val track = r.tracks().single()
        val notes = track.clips.single().rollNotes()
        assertEquals(expected, notes.map { it.tick })
        assertTrue(notes.all { it.velocity == 72 && it.pan == -30 && it.duration == 60 &&
            it.key == 49 && it.voice == 3 && it.channel == 9 })
    }

    @Test fun probabilityAndRouting() {
        val p = Pattern().put(0, 0, Strike(chance = 0)).put(1, 0, Strike()).put(4, 0, Strike())
        val r = Rack(listOf(p))
        assertEquals(2, r.triggers().size)
        assertEquals(1, r.channel(1, Channel(mute = true)).triggers().size)
        assertEquals(5, r.channel(4, Channel(solo = true)).triggers().single().note.voice)
        assertEquals(5, r.bus(0, Channel(mute = true)).triggers().single().note.voice)
        assertTrue(r.channel(4, Channel(bus = 0)).bus(0, Channel(mute = true)).tracks().isEmpty())
        val probability = (0..999).count { chanceRoll(7,it) < 50 }
        assertTrue(probability in 420..580)
        assertTrue(r.copy(bypass = true).at(0) == null)
    }

    @Test fun portableRackAndConvertedClips() {
        val root = Files.createTempDirectory("rack").toFile()
        try {
            val store = ProjectStore(root)
            val a = Pattern(128, 40).fill(2, 2).put(1, 127, Strike(127,100,-12,70,-10,3))
            val rack = Rack(listOf(a, Pattern(19).fill(3,4)), listOf(0,1,0)).channel(1, Channel(bus=3))
            val p = Project(arrangement = SongLayout(tracks = rack.tracks(), rack = rack))
            store.save(listOf(p))
            assertEquals(p, store.load().single())
            val file = ByteArrayOutputStream()
            store.export(p, file)
            assertEquals(p.arrangement, store.importProject(file.toByteArray().inputStream()).arrangement)
        } finally { root.deleteRecursively() }
    }

    @Test fun lateRollAndDenseConversion() {
        val delayed = Pattern(2, 50).put(2, 1, Strike(repeats = 8, shift = 120))
        val rack = Rack(listOf(delayed))
        val hits = rack.triggers()
        assertEquals(8, hits.size)
        assertEquals(480, hits.last().note.end)
        assertTrue(hits.all { it.note.duration >= 12 })
        assertEquals(64, rack.packet().size)
        assertEquals(0, rack.copy(bypass = true).packet().size)
        val dense = Rack(listOf(Pattern(128).fill(2,1,repeats = 8)), List(9) { 0 })
        val clips = dense.tracks().single().clips
        assertEquals(2, clips.size)
        val absolute = clips.flatMap { clip -> clip.rollNotes().map { it.tick + clip.start * STEP } }
        assertEquals(dense.triggers().map { it.note.tick }, absolute)
    }

    @Test fun versionThreeNotesDefaultToOriginalVoice() {
        val bytes = ByteArrayOutputStream()
        java.io.DataOutputStream(bytes).use { data ->
            with(data) {
                writeInt(1)
                writeUTF("Keys")
                writeInt(0)
                writeBoolean(false)
                writeBoolean(false)
                writeInt(100)
                writeInt(0)
                writeInt(1)
                writeInt(0)
                writeInt(16)
                writeUTF("")
                writeInt(0)
                writeInt(60)
                writeInt(0)
                writeInt(80)
                repeat(4) { writeBoolean(false) }
                writeInt(1)
                writeInt(240)
                writeInt(480)
                writeByte(72)
                writeByte(100)
                writeByte(3)
                writeShort(-30)
                writeByte(42)
                writeByte(8)
                writeBoolean(false)
                writeInt(1)
                writeInt(0)
                writeUTF("Intro")
            }
        }
        val old = SongLayout.read(java.io.DataInputStream(bytes.toByteArray().inputStream()), 3)
        assertEquals(Rack(), old.rack)
        assertEquals("Intro", old.markers[0])
        assertEquals(Note(240,480,72,100,3,-30,42,8), old.tracks.single().clips.single().rollNotes().single())
    }
}
