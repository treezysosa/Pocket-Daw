package studio.pocket

val beatStarters = listOf(Session.HIP, Session.TRAP, Session.SOUL, Session.DRILL, Session.BOOM)

// Only reuse a pristine, unshared pattern. Hidden steps belong to the user too.
fun Rack.addStarter(index: Int, style: Session): Pair<Rack, Int>? {
    require(style in beatStarters)
    val reuse = patterns[index] == Pattern() && chain.count { it == index } == 1
    if (!reuse && (patterns.size == 16 || chain.size == 32)) return null
    val beat = style.create().arrangement.rack.patterns.single()
    val id = if (reuse) index else patterns.size
    val result = if (reuse) pattern(id, beat) else copy(patterns = patterns + beat, chain = chain + id)
    return result.copy(bypass = false) to id
}

// Reject partial voicings at MIDI boundaries and when scale lock excludes a tone.
fun chordAdditions(notes: List<Note>, anchor: Note, shape: String, root: Int,
                   intervals: String, lock: Boolean): List<Note> {
    val keys = voicing(anchor.key, shape, root, intervals, lock, 0, false)
    if (keys.size != shapes.getValue(shape).size) return emptyList()
    val existing = notes.filter { it.tick == anchor.tick && it.channel == anchor.channel &&
        it.voice == anchor.voice }.map { it.key }.toSet()
    val added = keys.filterNot { it in existing }.map { anchor.copy(key = it) }
    return if (notes.size + added.size <= NOTE_LIMIT) added else emptyList()
}
