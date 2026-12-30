package studio.pocket

import kotlin.test.*
import java.nio.file.Files

class MixerTest {
    @Test fun recallAndRouting() {
        val root=Files.createTempDirectory("mixer").toFile()
        try {
            val strip=Strip(80,-32,142,true,true,64,17,53,true,2,
                Effects((1..8).map { Insert.default(it) }))
            val layout=SongLayout(mixer=Mixer(presets=mapOf("Vocal" to strip)))
                .withStrip(0,strip).withStrip(68,Strip(gain=71))
            val p=Project(arrangement=layout)
            ProjectStore(root).save(listOf(p))
            assertEquals(p,ProjectStore(root).load().single())
            assertEquals(strip,layout.strip(0))
            assertEquals(1,layout.reorder(listOf(0,2,1)).strip(0).key)
            assertEquals(RACK_BUS,layout.reorder(listOf(0,1)).strip(0).key)
            assertFails { layout.withStrip(68,Strip(sendA=100)) }
            assertFails { layout.withStrip(64,Strip(output=64)) }
            assertFails { Strip(output=42) }
        } finally { root.deleteRecursively() }
    }
}
