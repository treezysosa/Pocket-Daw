package studio.pocket

import org.junit.Assert.assertEquals
import org.junit.Test
import androidx.test.platform.app.InstrumentationRegistry
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files

class BridgeTest {
    @Test fun liveMasterSignal() {
        NativeEngine.clearSong()
        NativeEngine.configure(4,0)
        NativeEngine.tone(0,96000,69,127,0,0,0,10000,0,false,0)
        NativeEngine.finishLane(0)
        NativeEngine.masterMode(1)
        try {
            val rate=NativeEngine.start(120)
            check(rate>0)
            val buffer=FloatArray(131072)
            var n=0
            for(i in 0 until 250) {
                if(NativeEngine.position()>=rate/5) {
                    n=NativeEngine.masterRead(buffer)
                    if(n>=16384) break
                }
                Thread.sleep(10)
            }
            check(n>=16384)
            val meter=Analyzer(rate)
            meter.feed(buffer,n)
            val r=meter.read(8192)
            assertEquals(440.0,r.hz,1.0)
            assertEquals(1.0,r.correlation,.001)
            assertEquals(decibels(.26),r.maximum,.2)
        } finally {
            NativeEngine.masterMode(0)
            NativeEngine.stop()
        }
    }

    @Test fun bundledPluginsAndPrivateAudioShare() {
        val modules=verifyModules(NativeEngine.scanModules())
        assertEquals(moduleCatalog,modules)
        val app=InstrumentationRegistry.getInstrumentation().targetContext
        val dir=java.io.File(app.cacheDir,"shared-audio").apply { mkdirs() }
        val root=Files.createTempDirectory(app.cacheDir.toPath(),"sdk").toFile()
        val file=java.io.File(dir,"preview.wav")
        try {
            val store=ProjectStore(root)
            val notes=Clip(0,4,notes=listOf(Note(0,960,60)))
            val patch=factory(Instrument.LUMEN).values.first()
            val track=Track("SDK",0,listOf(notes),patch=patch)
            val song=ModulePreset(modules[1],insert=Insert.default(41)).apply(SongLayout(listOf(track)),0)
            val project=Project(arrangement=song)
            store.bounce(project,0,file)
            val authority=app.packageName+".audio"
            val uri=androidx.core.content.FileProvider.getUriForFile(app,authority,file)
            check(uri.scheme=="content")
            app.contentResolver.openInputStream(uri)!!.use { check(it.read()==82) }
            check(runCatching { androidx.core.content.FileProvider.getUriForFile(app,authority,root) }.isFailure)
            store.prepare(project)
            NativeEngine.configure(4,0)
            check(NativeEngine.start(120)>0)
            repeat(100) { if(NativeEngine.info(3)==0) Thread.sleep(10) }
            check(NativeEngine.info(3)>0)
        } finally { NativeEngine.stop(); file.delete(); root.deleteRecursively() }
    }

    @Test fun automationOverrideAndReturn() {
        NativeEngine.clearSong()
        NativeEngine.configure(4,0)
        NativeEngine.tone(0,96000,69,127,0,0,0,10000,0,false,0)
        NativeEngine.finishLane(0)
        NativeEngine.automate(0,0,Lane(0,0,listOf(Knot(0,25))).packet())
        try {
            val rate=NativeEngine.start(120)
            check(rate>0)
            fun measured():Int {
                val start=NativeEngine.position()
                repeat(150) {
                    if(NativeEngine.position()-start<rate/10) Thread.sleep(10)
                }
                NativeEngine.meter(0)
                val after=NativeEngine.position()
                repeat(150) {
                    if(NativeEngine.position()-after<rate/20) Thread.sleep(10)
                }
                return NativeEngine.meter(0)
            }
            check(measured() in 640..660)
            NativeEngine.ride(0,0,75)
            check(measured() in 1940..1960)
            NativeEngine.ride(-1,0,0)
            check(measured() in 640..660)
        } finally { NativeEngine.stop() }
    }

    @Test fun livePolyphonyAndPanic() {
        NativeEngine.clearSong()
        NativeEngine.configure(4,0)
        try {
            check(NativeEngine.start(120)>0)
            val patch=factory(Instrument.FLUX).values.first()
            for(key in listOf(60,64,67)) {
                val packet=patch.livePackets(Note(0,240,key),0,60,emptyMap()).single()
                check(NativeEngine.live(key,packet.first,packet.second))
            }
            repeat(100) { if(NativeEngine.info(3)==0) Thread.sleep(10) }
            check(NativeEngine.info(3)>0)
            NativeEngine.expression(1000,40)
            check(NativeEngine.live(-60))
            check(NativeEngine.live(0))
        } finally { NativeEngine.stop() }
    }

    @Test fun offlineStretchAndWarp() {
        val pcm=AudioBuffer(48000,1,ShortArray(48000) { (10000*kotlin.math.sin(2*Math.PI*220*it/48000)).toInt().toShort() })
        val result=pcm.stretch(72000,12,0)
        assertEquals(72000,result.frames)
        val crossings=(12000 until 60000).count { result.data[it-1]<0 && result.data[it]>=0 }
        check(kotlin.math.abs(crossings-440)<6) { "Pitch was $crossings Hz" }
        val hit=AudioBuffer(48000,1,ShortArray(48000).apply { set(24000,21000) })
        val warp=hit.stretch(48000,0,2,listOf(Warp(24000,30000)))
        assertEquals(21000,warp.data[30000].toInt())
        assertEquals(21000,hit.data[24000].toInt())
    }
    @Test fun frozenLaneThroughGroupAndMaster() {
        val cache=InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        val root=Files.createTempDirectory(cache.toPath(),"mix").toFile()
        try {
            val store=ProjectStore(root)
            val clip=Clip(0,8,gain=100,notes=listOf(Note(0,1920,69,127)))
            val layout=SongLayout(listOf(Track("Keys",0,listOf(clip))))
                .withStrip(0,Strip(gain=50,output=64))
                .withStrip(64,Strip(gain=50))
            val p=Project(arrangement=layout)
            val tempo=Lane(MASTER,TEMPO_LANE,listOf(Knot(0,120,Curve.Step),Knot(960,60)))
            val plan=TakePlan(120,4,1,1,1,1,2,0).forSong(layout.withLane(tempo))
            assertEquals(168000L,plan.punch)
            assertEquals(192000L,plan.length)
            val mapped=store.bounce(p.copy(arrangement=layout.withLane(tempo)),0,java.io.File(root,"mapped.wav"))
            assertEquals(288000,Wave.inspect(mapped).bytes)
            val file=store.bounce(p,0,java.io.File(root,"output.wav"))
            assertEquals(192000,Wave.inspect(file).bytes)
            val q=file.inputStream().use { store.attach(p,"keys.wav",it) }
            val frozen=layout.replace(0,layout.tracks[0].copy(frozen=q.assets.single().hash))
            store.prepare(q.copy(arrangement=frozen))
            NativeEngine.configure(4,0)
            check(NativeEngine.start(120)>0)
            repeat(100) { if(NativeEngine.info(3)<640) Thread.sleep(10) }
            check(NativeEngine.info(3) in 640..660)
            check(NativeEngine.meter(0) in 1280..1310)
            check(NativeEngine.meter(64) in 640..660)
            frozen.withStrip(0,Strip(output=64)).publishMixer()
            repeat(100) {
                if(NativeEngine.info(3)>1250) return
                Thread.sleep(10)
            }
            error("Live fader did not change group output")
        } finally {
            NativeEngine.stop()
            NativeEngine.configure(4,100)
            root.deleteRecursively()
        }
    }
    @Test fun liveEffectBypassReachesOutput() {
        val store = ProjectStore(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir)
        val clip = Clip(0,32,gain=100,notes=listOf(Note(0,PPQ*8,69,127)))
        val fx = Effects(listOf(Insert(2,100,50,100)))
        try {
            store.prepare(Project(arrangement=SongLayout(listOf(Track("Test",0,listOf(clip),gain=100)),effects=fx)))
            NativeEngine.configure(4,0)
            check(NativeEngine.start(120)>0)
            repeat(100) { if (NativeEngine.info(3)<650) Thread.sleep(10) }
            check(NativeEngine.info(3) in 650..710)
            Effects(listOf(fx.inserts.single().copy(enabled=false))).publish()
            repeat(100) {
                if (NativeEngine.info(3)>2450) return
                Thread.sleep(10)
            }
            error("Limiter bypass failed")
        } finally {
            NativeEngine.stop()
            NativeEngine.configure(4,100)
        }
    }
    @Test fun eightInstrumentsRenderAndRelease() {
        val store = ProjectStore(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir)
        for (kind in Instrument.entries) {
            val patch = factory(kind).values.first()
            val key = if (kind == Instrument.VOLT || kind == Instrument.MOSAIC) 36 else 60
            val pcm = store.auditionPatch(Project(),patch,Note(0,STEP,key))
            check(pcm.any { it.toInt() != 0 }) { "$kind silent" }
            check(pcm.takeLast(4096).all { it.toInt() == 0 }) { "$kind stuck" }
        }
    }
    @Test fun instrumentReachesCallback() {
        val store = ProjectStore(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir)
        val clip = Clip(0,8,notes = listOf(Note(0,PPQ,60)))
        val track = Track("Lead",0,listOf(clip),patch = factory(Instrument.FLUX).values.first())
        try {
            store.prepare(Project(arrangement = SongLayout(listOf(track))))
            store.auditionPatch(Project(),factory(Instrument.VOLT).values.first(),Note(0,STEP,36))
            NativeEngine.configure(4,0)
            check(NativeEngine.start(120) > 0)
            repeat(100) {
                if (NativeEngine.info(3) > 50) return
                Thread.sleep(20)
            }
            error("Instrument track was silent after preview")
        } finally {
            NativeEngine.stop()
            NativeEngine.configure(4,100)
        }
    }
    @Test fun outputProcessesBuffers() {
        try {
            NativeEngine.clearSong()
            NativeEngine.clip(0, 16, 0, -1, 1, 60, 8000, 0, false, false, false)
            check(NativeEngine.start(120) > 0)
            repeat(100) {
                if (NativeEngine.callbackCount() >= 3) {
                    check(NativeEngine.info(0) > 0)
                    check(NativeEngine.info(4)>0 && NativeEngine.info(5)>=NativeEngine.info(0))
                    check(NativeEngine.info(6)>=0 && NativeEngine.info(7)>=0)
                    check(NativeEngine.resizePlayback(-1)==-1)
                    check(NativeEngine.resizePlayback(NativeEngine.info(5)+1)==-1)
                    NativeEngine.pause(true)
                    Thread.sleep(100)
                    val held = NativeEngine.position()
                    Thread.sleep(100)
                    check(held > 0 && held == NativeEngine.position())
                    NativeEngine.pause(false)
                    Thread.sleep(250)
                    check(NativeEngine.position() > held)
                    return
                }
                Thread.sleep(20)
            }
            error("No sustained Android output callbacks")
        } finally {
            NativeEngine.stop()
        }
    }

    @Test fun archivedWavReachesOutput() {
        val cache = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        val dir = Files.createTempDirectory(cache.toPath(), "wave").toFile()
        try {
            val store = ProjectStore(dir)
            val data = ByteBuffer.allocate(44 + 96000).order(ByteOrder.LITTLE_ENDIAN)
            data.put("RIFF".toByteArray()).putInt(96036).put("WAVEfmt ".toByteArray()).putInt(16)
                .putShort(1).putShort(1).putInt(48000).putInt(96000).putShort(2).putShort(16)
                .put("data".toByteArray()).putInt(96000)
            repeat(48000) { data.putShort((8192 * kotlin.math.sin(it * Math.PI / 48)).toInt().toShort()) }
            val p = store.attach(Project(), "test.wav", data.array().inputStream())
            val source = p.assets.single().hash
            val sample = analyzeSample(store.mediaFile(p.assets.single()))
            check(sample.peaks.max() > .24f && sample.root == 71)
            val patch = Patch(Instrument.MOSAIC, zones = slices(source, divisions(8)))
            check(store.auditionPatch(p,patch,Note(0,STEP,37)).any { it.toInt() != 0 })
            val original = Clip(0, 8, source, gain = 100)
            val track = Track("Wave", 1, original.split(4), gain = 100)
            val song = p.copy(arrangement = SongLayout(listOf(track), mapOf(0 to "Intro")))
            val archive = java.io.ByteArrayOutputStream()
            store.export(song, archive)
            val imported = store.importProject(archive.toByteArray().inputStream())
            store.prepare(imported)
            NativeEngine.configure(4, 0)
            check(NativeEngine.start(120) > 0)
            repeat(100) {
                if (NativeEngine.info(3) in 2480..2501) return
                Thread.sleep(20)
            }
            error("Expected a -12 dBFS test signal. Peak was ${NativeEngine.info(3)} / 10000")
        } finally {
            NativeEngine.stop()
            NativeEngine.configure(4, 100)
            dir.deleteRecursively()
        }
    }

    @Test fun importedMidiReachesCallback() {
        val cache = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        val dir = Files.createTempDirectory(cache.toPath(), "midi").toFile()
        try {
            val store = ProjectStore(dir)
            val bytes = java.io.ByteArrayOutputStream()
            Midi.write(bytes, listOf(Note(0, 1920, 69, 127)), 120, 4, 1)
            val clip = Clip(0, 16, gain = 100).withNotes(Midi.read(bytes.toByteArray().inputStream()))
            store.prepare(Project(arrangement = SongLayout(listOf(Track("Keys", 0, listOf(clip), gain = 100)))))
            NativeEngine.configure(4, 0)
            check(NativeEngine.start(120) > 0)
            repeat(100) {
                if (NativeEngine.info(3) in 2570..2601) return
                Thread.sleep(20)
            }
            error("Piano roll output did not reach the expected peak")
        } finally {
            NativeEngine.stop()
            NativeEngine.configure(4, 100)
            dir.deleteRecursively()
        }
    }

    @Test fun liveRackReachesOutput() {
        try {
            NativeEngine.clearSong()
            NativeEngine.configure(4, 0)
            check(NativeEngine.start(120) > 0)
            Thread.sleep(150)
            assertEquals(0, NativeEngine.info(3))
            val rack = Rack(patterns = listOf(Pattern(1).put(0, 0, Strike())))
            rack.publish()
            repeat(100) {
                if (NativeEngine.info(3) > 1500) return
                Thread.sleep(20)
            }
            error("Live rack did not reach the output")
        } finally {
            NativeEngine.stop()
            NativeEngine.clearSong()
            NativeEngine.configure(4, 100)
        }
    }

    @Test fun nativeTiming() {
        assertEquals(88200L, NativeEngine.frameAtTick(3840, 120, 44100))
    }
}
