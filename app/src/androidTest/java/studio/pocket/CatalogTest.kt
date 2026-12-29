package studio.pocket

import androidx.test.platform.app.InstrumentationRegistry
import java.nio.ByteBuffer
import java.security.MessageDigest
import org.junit.Test

class CatalogTest {
    @Test fun everySoundHasDistinctAudio() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val store = ProjectStore(context.cacheDir)
        val hashes = mutableSetOf<List<Byte>>()
        val digest = MessageDigest.getInstance("SHA-256")
        val project = Project()
        for (sound in catalog) {
            val patch = sound.patch
            val bytes = if (patch == null) {
                val wav = context.assets.open("drums/${sound.drum}.wav").use { it.readBytes() }
                wav.copyOfRange(44,wav.size)
            } else {
                val samples = store.auditionPatch(project,patch,Note(0,PPQ,60))
                val buf = ByteBuffer.allocate(samples.size*2)
                buf.asShortBuffer().put(samples)
                buf.array()
            }
            check(bytes.any { it.toInt() != 0 }) { "Silent ${sound.name}" }
            check(hashes.add(digest.digest(bytes).toList())) { "Duplicate ${sound.name}" }
        }
        check(hashes.size == 1200)
    }
}
