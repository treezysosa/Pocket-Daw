package studio.pocket

enum class HomeTool(val label: String) {
    NEW("New project"), TEMPLATES("Templates"), WRITE("Songwriter"), EXPORT("Export"),
    KEYS("Keyboard"), PADS("Drum pads"), SAMPLES("Sample editor"), FX("Effects"),
    CHANNELS("Channels"), AUTOMATION("Automation"), MASTER("Mastering"), INSTRUMENTS("Instruments")
}

val defaultHomeTools = listOf(HomeTool.NEW, HomeTool.TEMPLATES, HomeTool.WRITE, HomeTool.EXPORT)

fun homeTools(saved: String): List<HomeTool> {
    val chosen = saved.split(',').mapNotNull { id -> HomeTool.entries.find { it.name == id } }
    return (chosen + defaultHomeTools).distinct().take(defaultHomeTools.size)
}

fun List<HomeTool>.pin(slot: Int, tool: HomeTool): List<HomeTool> {
    require(size == defaultHomeTools.size && slot in indices)
    val existing = indexOf(tool)
    return toMutableList().apply {
        if (existing >= 0) this[existing] = this[slot]
        this[slot] = tool
    }
}
