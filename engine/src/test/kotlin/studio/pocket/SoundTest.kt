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
}
