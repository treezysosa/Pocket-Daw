package studio.pocket

import kotlin.test.*

class HomeToolsTest {
    @Test fun recoversMissingAndObsoleteChoices() {
        assertEquals(defaultHomeTools,homeTools(""))
        val recovered=homeTools("PADS,obsolete,PADS,MASTER")
        assertEquals(listOf(HomeTool.PADS,HomeTool.MASTER,HomeTool.NEW,HomeTool.TEMPLATES),recovered)
    }
    @Test fun pinSwapAndReload() {
        val pinned=defaultHomeTools.pin(0,HomeTool.KEYS)
        val swapped=pinned.pin(3,HomeTool.KEYS)
        assertEquals(HomeTool.EXPORT,swapped.first())
        assertEquals(HomeTool.KEYS,swapped.last())
        assertEquals(swapped,homeTools(swapped.joinToString(",") { it.name }))
        assertEquals(HomeTool.NEW,defaultHomeTools.first())
        assertFails { pinned.pin(4,HomeTool.PADS) }
    }
}
