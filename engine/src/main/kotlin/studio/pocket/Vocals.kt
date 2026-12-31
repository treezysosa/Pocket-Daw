package studio.pocket

// A recording can target a track that will only exist after the transaction commits.
fun SongLayout.recordDestination(row: Int): SongLayout {
    if (row in tracks.indices) return this
    require(row == tracks.size && row < 64) { "Choose an existing track or free a track slot." }
    return copy(tracks=tracks + Track("Vocal ${row+1}", row%8))
}

enum class VocalPreset(val title: String, val chain: List<Insert>) {
    CLEAR("Clear lead", listOf(Insert(7,42,48,75), Insert(1,38,54,85))),
    ROOM("Small room", listOf(Insert(1,32,50,80), Insert(19,35,48,18))),
    AIR("Wide plate", listOf(Insert(7,50,46,70), Insert(18,64,68,22))),
    TUNE("Hard tune", listOf(Insert(40,100,100,100), Insert(1,42,56,80)))
}

fun SongLayout.addVocalPreset(row: Int, preset: VocalPreset): SongLayout {
    require(row in tracks.indices)
    val channel = strip(row)
    val effects = channel.effects
    require(effects.inserts.size + preset.chain.size <= 8) { "Free two insert slots first." }
    return withStrip(row,channel.copy(effects=effects.copy(inserts=effects.inserts+preset.chain)))
}
