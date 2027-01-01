package studio.pocket

import androidx.test.platform.app.InstrumentationRegistry
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import org.junit.Test

class StreamingTest {
    @Test fun playbackWrapsInSongTime() {
        val cache=InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        val root=Files.createTempDirectory(cache.toPath(),"loop").toFile()
        try {
            ProjectStore(root).prepare(Project())
            NativeEngine.configure(4,0)
            check(NativeEngine.startRange(120,6,6)==0)
            check(NativeEngine.startRange(120,4,6)>0)
            var previous=960L
            var wraps=0
            for(i in 1..300) {
                Thread.sleep(10)
                val tick=NativeEngine.songTick()
                check(tick in 960L until 1440L)
                if(tick<previous && ++wraps==2) break
                previous=tick
            }
            check(wraps==2)
        } finally {
            NativeEngine.stop()
            NativeEngine.configure(4,100)
            root.deleteRecursively()
        }
    }

    @Test fun loudnessMatchedWave() {
        val cache=InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        val root=Files.createTempDirectory(cache.toPath(),"matched").toFile()
        try {
            val store=ProjectStore(root)
            val opt=MixOptions(bits=16,tail=0,dry=true,source=0,loudness=LoudnessTarget(-16,-2))
            val data=ByteBuffer.allocate(48000*4+44).order(ByteOrder.LITTLE_ENDIAN)
            data.put(wavHeader(opt,48000L))
            repeat(48000) { i ->
                val value=(1600*kotlin.math.sin(2*kotlin.math.PI*i/48)).toInt().toShort()
                data.putShort(value).putShort(value)
            }
            val project=store.attach(Project(),"Calibration.wav",data.array().inputStream())
            val clip=Clip(0,8,project.assets.single().hash,gain=100)
            val song=SongLayout(listOf(Track("Calibration",0,listOf(clip),gain=100)))
            val out=ByteArrayOutputStream()
            store.mix(project.copy(bpm=120,arrangement=song),opt,out)
            check(out.size()==data.capacity())
            val samples=ByteBuffer.wrap(out.toByteArray(),44,48000*4).order(ByteOrder.LITTLE_ENDIAN)
            val meter=Analyzer(48000)
            meter.feed(FloatArray(96000) { samples.short/32768f })
            val measured=meter.read()
            check(kotlin.math.abs(measured.integrated+16)<.1 && measured.maximum < -2)
        } finally { root.deleteRecursively() }
    }

    @Test fun longClipPlaybackAndExport() {
        val cache=InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        val root=Files.createTempDirectory(cache.toPath(),"stream").toFile()
        try {
            val store=ProjectStore(root)
            val opt=MixOptions(bits=16,tail=0,dry=true,source=0)
            val frames=288000
            val data=ByteBuffer.allocate(frames*4+44).order(ByteOrder.LITTLE_ENDIAN)
            data.put(wavHeader(opt,frames.toLong()))
            repeat(frames) { i ->
                val value=if(i<70000) 0 else 8192
                data.putShort(value.toShort()).putShort((-value).toShort())
            }
            val media=store.attach(Project(),"Long.wav",data.array().inputStream())
            val clip=Clip(0,48,media.assets.single().hash,gain=100)
            val p=media.copy(arrangement=SongLayout(listOf(Track("Long",0,listOf(clip),gain=100))))
            val out=ByteArrayOutputStream()
            store.mix(p,opt,out)
            check(data.array().contentEquals(out.toByteArray()))
            store.prepare(p,streamClips=true)
            NativeEngine.configure(4,0)
            check(NativeEngine.start(120)>0)
            check(NativeEngine.info(8)==1 && NativeEngine.info(10) in 1..270000)
            // First sound is beyond all four primed pages.
            for(attempt in 0 until 300) {
                if(NativeEngine.info(3)>=2490) break
                Thread.sleep(10)
            }
            check(NativeEngine.info(3)>=2490 && NativeEngine.info(11)==0)
            NativeEngine.stop()
            store.prepare(p)
            check(NativeEngine.start(120)>0)
            check(NativeEngine.info(8)==0 && NativeEngine.info(10)>=frames*4)
        } finally {
            NativeEngine.stop()
            NativeEngine.configure(4,100)
            root.deleteRecursively()
        }
    }
}
