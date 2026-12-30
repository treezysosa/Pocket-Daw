package studio.pocket

import java.nio.file.Files
import kotlin.test.*

class ModuleTest {
    private val voice=ModulePreset(moduleCatalog[0],patch=factory(Instrument.LUMEN).values.last())
    private val effect=ModulePreset(moduleCatalog[1],insert=Insert(41,23,54,67,false,89,4))

    @Test fun upgradeAutomationProjects() {
        val folder=Files.createTempDirectory("upgrade").toFile()
        try {
            val p=Project(arrangement=SongLayout().withLane(Lane(MASTER,0,listOf(Knot(0,90)))))
            ProjectStore(folder).save(listOf(p))
            val file=java.io.File(folder,"projects")
            val bytes=file.readBytes()
            val buffer=java.nio.ByteBuffer.wrap(bytes)
            buffer.putInt(7,9)
            buffer.putLong(bytes.size-8,java.util.zip.CRC32().apply { update(bytes,0,bytes.size-8) }.value)
            file.writeBytes(bytes)
            assertEquals(p,ProjectStore(folder).load().single())
        } finally { folder.deleteRecursively() }
    }
    @Test fun validateBindings() {
        val rows=arrayOf("studio.pocket.lumen|Lumen|Phase modulation|voice|8|1|1|0|ok",
            "studio.pocket.ember|Ember|Harmonic exciter|insert|41|1|1|0|ok")
        assertEquals(moduleCatalog,verifyModules(rows))
        for(bad in listOf(rows[1],rows[0].replace("|8|","|7|"),rows[0].replace("|1|","|2|"),
            rows[0].replace("ok","failed"),"unregistered"))
            assertFails { verifyModules(arrayOf(bad,rows[1])) }
    }

    @Test fun portablePresets() {
        for(p in listOf(voice,effect)) {
            val data=p.encode()
            assertEquals(p,ModulePreset.decode(data.inputStream(),p.spec))
            for(bytes in listOf(data+0.toByte(),data.copyOf(data.size-1),ByteArray(1025),
                data.clone().apply { this[0]=0 },data.clone().apply { this[7+p.spec.key.length]=2 }))
                assertFails { ModulePreset.decode(bytes.inputStream(),p.spec) }
            assertFails { ModulePreset.decode(data.inputStream(),if(p==voice) effect.spec else voice.spec) }
        }
        assertFails { effect.copy(insert=Insert.default(1)) }
        assertFails { voice.copy(patch=voice.patch!!.copy(zones=listOf(Zone()))) }
    }

    @Test fun projectAndAutomation() {
        val layout=effect.apply(voice.apply(SongLayout(),1),1)
            .withLane(Lane(1,9,listOf(Knot(0,1),Knot(480,89))))
        assertEquals(effect.insert,layout.strip(1).effects.inserts.single())
        assertEquals(voice.patch,layout.tracks[1].patch)
        assertTrue(layout.controls(1,120).any { it.name.contains("Ember") })
        var chain=layout
        repeat(7) { chain=effect.apply(chain,1) }
        assertFails { effect.apply(chain,1) }
        val folder=Files.createTempDirectory("module").toFile()
        try {
            val project=Project(arrangement=layout)
            ProjectStore(folder).save(listOf(project))
            assertEquals(project,ProjectStore(folder).load().single())
        } finally { folder.deleteRecursively() }
    }
}
