package studio.pocket

import java.io.*
import java.nio.file.Files
import java.util.zip.*
import kotlin.test.*

class SoundTest {
    @Test fun offlineCatalog() {
        assertEquals(1200,catalog.size)
        assertEquals(1200,catalog.map { it.name }.distinct().size)
        assertEquals(950,catalog.mapNotNull { it.patch }.distinct().size)
        assertEquals(250,catalog.search("","Drums",null).size)
        assertEquals(17,catalog.search("kIcK",null,null).size)
        genres.forEach { assertTrue(catalog.search("",null,it).size >= 50) }
        assertEquals(listOf(150,100,150,100,100,100,75,75,100,250),
            catalog.groupingBy { it.category }.eachCount().values.toList())
    }

    private fun pack(vararg entries: Pair<String,ByteArray>): InputStream {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { zip ->
            for ((name,data) in entries) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(data)
                zip.closeEntry()
            }
        }
        return bytes.toByteArray().inputStream()
    }

    @Test fun validateBeforeInstalling() {
        val dir = Files.createTempDirectory("samples").toFile()
        try {
            val store = ProjectStore(dir)
            val wave = File("../app/src/main/assets/drums/3.wav").readBytes()
            for (name in listOf("../bad.wav","/bad.wav","nested/../bad.wav","a\\b.wav","x.exe","x.zip")) {
                assertFails { store.importPack(Project(),pack("kit/a.wav" to wave,name to wave)) }
            }
            assertFails { store.importPack(Project(),pack("bad.wav" to byteArrayOf(1))) }
            assertTrue(store.media.listFiles()!!.isEmpty())
            val p = store.importPack(Project(),pack("kit/a.wav" to wave,"copy.wav" to wave))
            assertEquals(1,p.assets.size)
            val out = ByteArrayOutputStream()
            store.exportPack(p,out)
            val restored = store.importPack(Project(),out.toByteArray().inputStream())
            assertEquals(p.assets.single().hash,restored.assets.single().hash)
        } finally { dir.deleteRecursively() }
    }

    @Test fun selectedPackRoundTrip() {
        val dir=Files.createTempDirectory("selection").toFile()
        try {
            val store=ProjectStore(dir)
            val p=store.importWaves(Project(),listOf("A.wav","B.wav","C.wav")) {
                File("../app/src/main/assets/drums/$it.wav").inputStream()
            }
            val ids=p.assets.map { it.hash }
            val selection=listOf(ids[2],ids[0])
            val bytes=ByteArrayOutputStream()
            store.exportPack(p,bytes,selection)
            val restored=store.importPack(Project(),bytes.toByteArray().inputStream())
            assertEquals(selection,restored.assets.map { it.hash })
            for(invalid in listOf(emptyList(),selection+selection,selection+"missing")) {
                val output=ByteArrayOutputStream()
                assertFails { store.exportPack(p,output,invalid) }
                assertEquals(0,output.size())
            }
        } finally { dir.deleteRecursively() }
    }

    @Test fun indexedDiscovery() {
        val index=SoundIndex(catalog)
        val sound=catalog.first { it.genre=="Hip-hop" }
        assertTrue(sound in index.search("hiphop   "+sound.name.lowercase()))
        assertTrue(sound in index.search(sound.name+" hip-hop"))
        assertTrue(index.search("kick","Drums","Trap").all { it.genre=="Trap" })
        val recent=(1..24).map { it.toString() }.visited("12").visited("new")
        assertEquals(24,recent.size)
        assertEquals(listOf("new","12"),recent.take(2))
        assertEquals(1,recent.count { it=="12" })
    }

    @Test fun multiFileKit() {
        val dir=Files.createTempDirectory("kit").toFile()
        try {
            val store=ProjectStore(dir)
            fun wav(i:Int)=File("../app/src/main/assets/drums/$i.wav").inputStream()
            assertFails { store.importWaves(Project(),listOf("one","invalid")) {
                if(it==0) wav(0) else byteArrayOf(0).inputStream()
            } }
            assertTrue(store.media.listFiles()!!.isEmpty())
            val p=store.importWaves(Project(),listOf("hat.wav","clap.wav","copy.wav")) { wav(it%2) }
            assertEquals(2,p.assets.size)
            val sounds=p.assets.map { Sound(it.name,"My WAVs","",null,36,asset=it) }
            assertEquals(1,SoundIndex(sounds).search("hat",folder="Imported").size)
            val ids=p.assets.map { it.hash }.reversed()
            val kit=p.drumKit(ids)
            assertEquals(Instrument.VOLT,kit.kind)
            ids.forEachIndexed { i,id ->
                assertEquals(id,kit.layers(Note(0,STEP,36+i),0).single().sample)
            }
            val pads=listOf(Zone(sample=ids[1],choke=2),Zone(sample=ids[0]),
                Zone(sample=ids[1],reverse=true,tune=-7,pan=35,level=80,choke=2))
            val song=p.installKit(0,pads,"  Night  ")
            val named=song.presets.getValue("Night")
            store.save(listOf(p.copy(arrangement=song)))
            assertEquals(song,ProjectStore(dir).load().single().arrangement)
            assertEquals(named,song.tracks.first().patch)
            assertEquals(pads[2].copy(root=38,low=38,high=38),named.layers(Note(0,STEP,38),0).single())
            assertEquals(pads.map { it.sample },named.zones.map { it.sample })
            assertTrue(p.installKit(0,pads," ").presets.isEmpty())
            assertFails { p.copy(arrangement=song).installKit(0,pads,"Night") }
            assertFails { p.padKit(List(17) { pads.first() }) }
            assertFails { p.drumKit(ids+ids) }
            assertFails { p.drumKit(emptyList()) }
            assertFails { p.drumKit(listOf("missing")) }
        } finally { dir.deleteRecursively() }
    }
}
