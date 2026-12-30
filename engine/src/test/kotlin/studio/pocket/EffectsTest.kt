package studio.pocket

import java.nio.file.Files
import kotlin.test.*

class EffectsTest {
    @Test fun recallChainAndPresets() {
        val root = Files.createTempDirectory("effects").toFile()
        try {
            assertEquals(41,processors.size)
            val presets = (1..processors.size).associate { i ->
                val slot = Insert.default(i).copy(enabled=i%2==0,target=85,beats=128)
                assertEquals(slot,Insert.read(slot.packet()))
                slot.type.name to slot
            }
            val fx = Effects(presets.values.toList().takeLast(8),presets)
            val song = Project(arrangement=SongLayout(effects=fx))
            ProjectStore(root).save(listOf(song))
            assertEquals(song,ProjectStore(root).load().single())
            assertFails { fx.copy(inserts=fx.inserts+Insert.default(1)) }
            assertFails { Insert.read(-1) }
        } finally { root.deleteRecursively() }
    }
}
