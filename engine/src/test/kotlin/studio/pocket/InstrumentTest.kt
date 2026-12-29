package studio.pocket

import kotlin.test.*
import java.io.ByteArrayOutputStream
import java.nio.file.Files

class InstrumentTest {
    @Test fun patchRecallAndProtocol() {
        val presets = Instrument.entries.flatMap { factory(it).toList() }.toMap()
        val tracks = presets.map { Track(it.key, 0, patch = it.value) }
        val p = Project(arrangement = SongLayout(tracks, presets = presets))
        val root = Files.createTempDirectory("presets").toFile()
        try {
            ProjectStore(root).save(listOf(p))
            assertEquals(p, ProjectStore(root).load().single())
        } finally { root.deleteRecursively() }
        assertEquals(42, Param.entries.size)
    }

    @Test fun layersAndMono() {
        val clip = Clip(2, 4, notes = listOf(Note(0,480,60), Note(240,240,60)))
        val t = Track("Notes",0,listOf(clip))
        val patch = Patch(Instrument.ATLAS,zones = listOf(Zone(), Zone(reverse = true),Zone(maxVelocity = 12)))
        assertEquals(4, instrumentHits(t,patch).size)
        assertEquals(listOf(false,true),instrumentHits(t,patch.set(Param.ROTATE,1)).map { it.zone.reverse })
        val mono = Patch(Instrument.CITRON)
        val first = instrumentHits(t,mono).first()
        assertEquals(480L,first.tick)
        assertEquals(240,first.limit)
        assertEquals(63,first.packet(t,mono,-1).size)
    }

    @Test fun programChanges() {
        val data = ByteArrayOutputStream()
        val notes = listOf(Note(0,240,60,program = 3,bank = 2), Note(240,240,64,program = 98,bank = 0))
        Midi.write(data,notes,120,4,1)
        assertEquals(notes,Midi.read(data.toByteArray().inputStream()))
    }
}
