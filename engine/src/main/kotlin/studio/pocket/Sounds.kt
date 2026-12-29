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

private fun Profile.make(i: Int): Patch {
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
        RELEASE to scale(release,29), CUTOFF to cutoff+i*19%34, RESONANCE to i*7%54,
        RATE to 17+i*11%63, DEPTH to if (category=="SFX") 30+i%70 else i%14,
        SYNC to if (category=="Leads" && i%3==0) 1 else 0)
    return Patch(Instrument.PRISM,params)
}

val catalog: List<Sound> by lazy {
    val shades = listOf("Amber","Frost","Iris","Pearl","Smoke","Cobalt","Rust","Silver","Jade","Rose")
    buildList {
        for ((j,p) in profiles.withIndex()) repeat(p.count) { i ->
            add(Sound("${shades[i%10]} ${p.category} ${i/10+1}",p.category,
                genres[(i+j*5)%genres.size],p.make(i),p.key))
        }
        repeat(250) { i ->
            add(Sound("${drums[i%15]} ${i/15+1}","Drums",genres[i%genres.size],null,36,i))
        }
    }
}

fun List<Sound>.search(query: String, category: String?, genre: String?) = filter {
    (category == null || it.category == category) && (genre == null || it.genre == genre) &&
        "${it.name} ${it.genre} ${it.category}".contains(query.trim(),true)
}
