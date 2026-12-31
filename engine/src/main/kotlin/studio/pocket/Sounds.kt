package studio.pocket

import studio.pocket.Param.*

data class Sound(val name: String, val category: String, val genre: String,
                 val patch: Patch?, val key: Int, val drum: Int = -1, val asset: Asset? = null)

val genres = listOf("Hip-hop","Trap","Drill","R&B","Soul","Boom bap","Memphis rap","Detroit rap",
    "West Coast","Pop","EDM","House","Techno","Afrobeat","Dancehall","Reggaeton","Lo-fi",
    "Jazz","Cinematic","Ambient","Rock","Gospel")

private val drums = listOf("Cymbal","Open hat","Closed hat","Kick","808","Snare","Clap","Tom",
    "Percussion","Rimshot","Shaker","Crash","Riser","Impact","SFX")

// The profiles control the oscillator palette, envelope, harmonic intervals and brightness.
private data class Profile(val category: String, val count: Int, val waves: String,
    val intervals: List<Int>, val attack: Int, val decay: Int, val sustain: Int, val release: Int,
    val cutoff: Int, val key: Int = 60)

private val profiles = listOf(
    Profile("Bass",150,"0123",listOf(-12,0,12),2,260,70,90,32,40),
    Profile("Bells",100,"001",listOf(7,16,19,23,24),3,940,4,690,65,72),
    Profile("Keys",150,"0012",listOf(0,12,19,24),6,720,33,340,47),
    Profile("Plucks",100,"0123",listOf(0,7,12,19),1,165,2,120,50),
    Profile("Pads",100,"012",listOf(-12,0,7,12),340,660,85,950,42),
    Profile("Leads",100,"123",listOf(-12,0,7,12),8,245,78,210,59,67),
    Profile("Guitars",75,"112",listOf(0,12,19),2,490,16,160,48,52),
    Profile("Orchestral",75,"122",listOf(-12,0,12),105,440,78,410,39,55),
    Profile("SFX",100,"234",listOf(-19,-7,1,6,13,17),65,535,20,330,55)
)

// Envelope and filter offsets give each collection a shared starting character.
private data class Style(val brightness: Int, val tail: Int, val drift: Int, val drums: List<Int>)
private val styles = listOf(
    Style(-6,90,3,listOf(3,4,5,6,9)),       // Hip-hop
    Style(5,120,1,listOf(1,2,3,4,6,12)),    // Trap
    Style(-8,125,4,listOf(2,3,4,5,9,13)),   // Drill
    Style(-10,135,5,listOf(2,3,6,9,10)),    // R&B
    Style(-5,115,7,listOf(0,3,5,7,10)),     // Soul
    Style(-12,76,6,listOf(2,3,5,9)),        // Boom bap
    Style(-9,95,9,listOf(2,4,5,8,14)),    // Memphis
    Style(7,72,1,listOf(1,3,4,6,8)),        // Detroit
    Style(2,110,8,listOf(2,3,5,6,8)),       // West Coast
    Style(9,105,2,listOf(1,3,5,6,10,11)),   // Pop
    Style(12,130,4,listOf(1,3,6,11,12,13)), // EDM
    Style(6,80,2,listOf(1,2,3,6,10)),       // House
    Style(4,65,1,listOf(1,2,3,7,13,14)),    // Techno
    Style(5,88,2,listOf(3,7,8,9,10)),       // Afrobeat
    Style(1,85,3,listOf(3,5,7,8,9)),        // Dancehall
    Style(8,82,2,listOf(3,5,6,8,10)),       // Reggaeton
    Style(-17,112,13,listOf(2,3,5,9,10)),   // Lo-fi
    Style(-7,105,5,listOf(0,1,5,7,9)),      // Jazz
    Style(-4,170,6,listOf(0,7,11,12,13,14)),// Cinematic
    Style(-14,185,10,listOf(0,10,12,13,14)),// Ambient
    Style(10,95,5,listOf(0,1,3,5,7,11)),    // Rock
    Style(3,128,6,listOf(0,3,5,6,7,11))     // Gospel
)

private fun Profile.make(i: Int, style: Style): Patch {
    val long = category in listOf("Pads","Orchestral")
    val detune = if (long || category == "SFX") 23 else 7
    fun scale(ms: Int, stride: Int) = ms*(55+(i*stride)%100)/100
    val params = mapOf(
        WAVE1 to waves[i%waves.length].digitToInt(),
        WAVE2 to waves[(i/3+1)%waves.length].digitToInt(),
        WAVE3 to (if (category=="Guitars" && i%4==0) 4 else waves[(i/7+2)%waves.length].digitToInt()),
        LEVEL1 to 93, LEVEL2 to 25+i*17%58, LEVEL3 to 12+i*23%41,
        TUNE2 to intervals[i%intervals.size], TUNE3 to intervals[(i/intervals.size+1)%intervals.size],
        FINE2 to i*13%(detune*2+1)-detune, FINE3 to detune-i*7%(detune*2+1),
        PAN2 to -(i%5)*14, PAN3 to i%5*14,
        ATTACK to scale(attack,37), DECAY to scale(decay,41), SUSTAIN to sustain,
        RELEASE to scale(release,29)*style.tail/100, CUTOFF to (cutoff+i*19%34+style.brightness).coerceIn(18,100), RESONANCE to i*7%54,
        RATE to 17+i*11%63, DEPTH to if (category=="SFX") 30+i%70 else i%8+style.drift,
        SYNC to if (category=="Leads" && i%3==0) 1 else 0)
    return Patch(Instrument.PRISM,params)
}

val catalog: List<Sound> by lazy {
    val shades = listOf("Amber","Frost","Iris","Pearl","Smoke","Cobalt","Rust","Silver","Jade","Rose")
    buildList {
        for ((j,p) in profiles.withIndex()) repeat(p.count) { i ->
            val g = (i+j*5)%genres.size
            add(Sound("${shades[i%10]} ${p.category} ${i/10+1}",p.category,
                genres[g],p.make(i,styles[g]),p.key))
        }
        val counts = IntArray(genres.size) { index -> count { it.genre == genres[index] } }
        repeat(250) { i ->
            val g = styles.indices.filter { i%15 in styles[it].drums }.minBy { counts[it] }
            counts[g]++
            add(Sound("${drums[i%15]} ${i/15+1}","Drums",genres[g],null,36,i))
        }
    }
}

val Sound.browserId get() = asset?.hash ?: name
val Sound.folder get() = asset?.name?.substringBeforeLast('/', "")?.ifEmpty { "Top level" }

private fun String.searchKey() = lowercase().filter { it.isLetterOrDigit() }
private val spaces = Regex("\\s+")

class SoundIndex(sounds: List<Sound>) {
    private val records = sounds.map { sound ->
        sound to listOf(sound.name,sound.category,sound.genre).joinToString(" ") { it.searchKey() }
    }
    fun search(query: String, category: String? = null, genre: String? = null, folder: String? = null): List<Sound> {
        val terms = query.split(spaces).map { it.searchKey() }.filter { it.isNotEmpty() }
        return buildList {
            for ((sound,key) in records) {
                if (category != null && sound.category != category) continue
                if (genre != null && sound.genre != genre) continue
                if (folder != null && sound.folder != folder) continue
                if (terms.all { it in key }) add(sound)
            }
        }
    }
}

fun List<Sound>.search(query: String, category: String?, genre: String?) =
    SoundIndex(this).search(query,category,genre)

fun List<String>.visited(id: String) = (listOf(id) + this).filter { it.isNotBlank() }.distinct().take(24)

fun Project.drumKit(ids: List<String>): Patch {
    require(ids.size in 1..16 && ids.distinct().size == ids.size)
    val waves = assets.filter { it.name.endsWith(".wav",true) }.map { it.hash }.toSet()
    require(ids.all { it in waves }) { "Choose WAV files from this project." }
    return Patch(Instrument.VOLT, mapOf(Param.ATTACK to 0, Param.SUSTAIN to 100, Param.CUTOFF to 100),
        ids.mapIndexed { i,hash -> Zone(hash,36+i,36+i,36+i) })
}

// A pad carries its own settings when moved. Numbering is resolved on load.
fun Project.padKit(pads: List<Zone>): Patch {
    require(pads.size in 1..16)
    val base = drumKit(pads.map { it.sample }.distinct())
    return base.copy(zones = pads.mapIndexed { index, pad ->
        val key = 36 + index
        pad.copy(low = key, high = key, root = key)
    })
}

fun Project.installKit(row: Int, pads: List<Zone>, title: String): SongLayout {
    val patch = padKit(pads)
    val name = title.trim()
    val song = arrangement
    val next = song.replace(row, song.tracks[row].copy(patch = patch, frozen = ""))
    if (name.isEmpty()) return next
    require(name !in song.presets) { "Choose a new kit name." }
    return next.copy(presets = song.presets + (name to patch))
}
