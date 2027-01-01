package studio.pocket

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.io.File
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class Library(app: Application) : AndroidViewModel(app) {
    private val audioPrefs=app.getSharedPreferences("playback",0)
    var shortcuts by mutableStateOf(homeTools(audioPrefs.getString("homeTools","").orEmpty()))
        private set
    fun setHomeTools(tools: List<HomeTool>) {
        shortcuts=tools
        audioPrefs.edit().putString("homeTools", tools.joinToString(",") { it.name }).apply()
    }
    var advancedMode by mutableStateOf(audioPrefs.getBoolean("advanced",false))
        private set
    fun chooseAdvanced(enabled: Boolean) {
        advancedMode=enabled
        audioPrefs.edit().putBoolean("advanced",enabled).apply()
    }
    var playbackMode by mutableStateOf(PlaybackMode.entries.firstOrNull {
        it.name==audioPrefs.getString("mode","")
    } ?: PlaybackMode.SYSTEM)
        private set
    var loudnessTarget by mutableStateOf(LoudnessTarget())
    var bufferStatus by mutableStateOf("")
    fun choosePlayback(mode:PlaybackMode) {
        playbackMode=mode
        audioPrefs.edit().putString("mode",mode.name).apply()
    }
    var delivery by mutableStateOf<DeliveryTask?>(null)
        private set
    fun deliver(kind:Delivery,opt:MixOptions,output:Uri?=null,existing:Uri?=null,invite:Invitation?=null) {
        if(busy) return
        val job=DeliveryTask()
        val project=current
        delivery=job
        background({
            try { job.run(getApplication(),store,project,kind,opt,output,existing,invite) }
            finally { delivery=null }
        }) { message=if(output==null) "Transfer verified." else "File saved." }
    }
    init { Look.load(app) }
    fun exportText(uri:Uri) {
        val p=current
        background({ requireNotNull(resolver.openOutputStream(uri,"wt")).bufferedWriter().use { it.write(p.writing.text(p.name)) } }) { message="Lyrics and notes saved." }
    }
    private val resolver = app.contentResolver
    private val store by lazy { ProjectStore(File(app.filesDir, "studio")) }
    // Project media is content-addressed. Cache compact maps only, never the PCM.
    private val analysis=android.util.LruCache<String,SampleMap>(24)
    private fun sampleMap(asset:Asset):SampleMap {
        require(store.available(asset)) { "Relink ${asset.name} in Projects." }
        return analysis.get(asset.hash) ?: analyzeSample(store.mediaFile(asset)).also { analysis.put(asset.hash,it) }
    }
    suspend fun analyze(asset: Asset) = withContext(Dispatchers.IO) { sampleMap(asset) }
    suspend fun renderPreview(project: Project, patch: Patch, note: Note) =
        withContext(Dispatchers.IO) { writer.withLock { store.auditionPatch(project, patch, note) } }
    private val writer = Mutex()
    private var pending: Job? = null
    var items by mutableStateOf(emptyList<Project>())
        private set
    val current get() = items.first()
    var missing by mutableStateOf(emptySet<Asset>())
        private set
    var recording by mutableStateOf<RecordingSession?>(null)
        private set
    var playRange by mutableStateOf(PlayRange())
    var arm by mutableIntStateOf(-1)
    fun recoverTake(source: PendingAudio,row: Int) = transaction("Takes recovered.",source.folder) { old ->
        listOf(source.recover(store,old.first(),row))+old.drop(1)
    }
    fun record(options: RecordOptions) {
        if (busy || recording!=null) return
        val session=RecordingSession(options)
        recording=session
        transaction("Dry takes saved to Playlist.", afterSave={ arm=options.row }) { old ->
            val project=old.first()
            val target=project.arrangement.recordDestination(options.row)
            listOf(session.record(getApplication(),store,project.copy(arrangement=target)))+old.drop(1)
        }
    }
    override fun onCleared() { recording?.stopping=true; delivery?.cancel() }
    var busy by mutableStateOf(false)
        private set
    var dirty by mutableStateOf(false)
        private set
    var message by mutableStateOf("")
    val ready get() = items.isNotEmpty()

    init { load() }

    fun load() = transaction("") {
        verifyModules(NativeEngine.scanModules())
        val loaded = store.load()
        if (store.recovered) recovered = true
        loaded
    }

    private var recovered = false
    private val past = mutableStateListOf<SongLayout>()
    private val future = mutableStateListOf<SongLayout>()
    val canUndo get() = past.isNotEmpty()
    val canRedo get() = future.isNotEmpty()

    fun arrange(next: SongLayout) {
        if (busy || current.arrangement == next) return
        if (past.size == 64) past.removeAt(0)
        past.add(current.arrangement)
        future.clear()
        edit(current.copy(arrangement = next))
    }

    fun history(undo: Boolean) {
        val from = if (undo) past else future
        val to = if (undo) future else past
        if (busy || from.isEmpty()) return
        to.add(current.arrangement)
        edit(current.copy(arrangement = from.removeAt(from.lastIndex)))
    }

    private fun <T> background(task: () -> T, done: (T) -> Unit) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) { writer.withLock { task() } }
                busy = false
                done(result)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message = e.message ?: "Cannot read audio. Choose a 16-bit PCM WAV."
            } finally {
                busy = false
            }
        }
    }

    fun addWave(uri:Uri,done:()->Unit) = transaction("",afterSave=done) { old ->
        val name=resolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use {
            if(it.moveToFirst()) it.getString(0) else null
        } ?: "Audio"
        val next=requireNotNull(resolver.openInputStream(uri)).use { store.appendWave(old.first(),name,it) }
        listOf(next)+old.drop(1)
    }

    fun importMidi(uri: Uri, done: (List<Note>) -> Unit) = background({
        requireNotNull(resolver.openInputStream(uri)).use(Midi::read)
    }, done)

    fun exportMidi(uri: Uri, notes: List<Note>, format: Int) {
        val project = current
        background({
            requireNotNull(resolver.openOutputStream(uri, "wt")).use {
                Midi.write(it, notes, project.bpm, project.beats, format)
            }
        }) { message = "MIDI file exported." }
    }

    suspend fun refreshRack(rack: Rack) = withContext(Dispatchers.Default) {
        writer.withLock {
            ensureActive()
            rack.publish()
        }
    }

    var reference by mutableStateOf<String?>(null)
    fun preparePlayback(done: () -> Unit) {
        val session=performance
        val snapshot=if(session?.backing==false) current.copy(arrangement=SongLayout()) else current
        val comparison=reference
        background({ store.prepare(snapshot,live=session?.patch,reference=comparison,streamClips=session!=null || !playRange.active) }) { session?.sources=it; done() }
    }

    fun waveLength(asset: Asset, done: (Int) -> Unit) {
        val bpm = current.bpm
        background({ Wave.inspect(store.mediaFile(asset)).steps(bpm) }, done)
    }


    fun edit(p: Project) {
        if (busy || current == p) return
        val old=current
        if(old.arrangement.tracks.map { it.name }!=p.arrangement.tracks.map { it.name }) arm=-1
        val tracks=p.arrangement.tracks.map { track ->
            if (track.frozen.isEmpty() || (old.bpm==p.bpm &&
                old.arrangement.automation.find { it.target==TEMPO_LANE }==p.arrangement.automation.find { it.target==TEMPO_LANE } && old.arrangement.tracks.any {
                it.frozen==track.frozen && it.patch==track.patch && it.clips==track.clips
            })) track else track.copy(frozen="")
        }
        items = listOf(p.copy(arrangement=p.arrangement.copy(tracks=tracks))) + items.drop(1)
        dirty = true
        schedule(400)
    }

    fun flush() {
        if (dirty && !busy) schedule(0)
    }

    private fun schedule(wait: Long) {
        pending?.cancel()
        val snapshot = items
        pending = viewModelScope.launch {
            delay(wait)
            try {
                withContext(Dispatchers.IO) { writer.withLock { store.save(snapshot) } }
                dirty = false
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message = "Autosave failed. Use Save to retry. ${e.message.orEmpty()}"
            }
        }
    }

    // Serialize operations with autosaves, and publish changes only after committing.
    private fun transaction(success: String, recoveredFolder: File?=null, afterSave: () -> Unit = {}, change: (List<Project>) -> List<Project>) {
        if (busy) return
        busy = true
        pending?.cancel()
        val before = items
        val unsaved = dirty
        val knownMissing = missing
        viewModelScope.launch {
            try {
                val (next, lost) = withContext(Dispatchers.IO) {
                    writer.withLock {
                        if (unsaved) store.save(before)
                        val result = change(before)
                        if (recording!=null) recording?.status="Saving takes"
                        if (before.isNotEmpty()) store.save(result)
                        recording?.folder?.deleteRecursively()
                        recoveredFolder?.deleteRecursively()
                        val active=result.first()
                        val changed=before.firstOrNull()?.let { it.id!=active.id || it.assets!=active.assets } ?: true
                        val lost=if(changed || knownMissing.isNotEmpty()) store.damagedMedia(active)
                            else active.assets.filterNot(store::available).toSet()
                        result to lost
                    }
                }
                if (before.firstOrNull()?.id != next.first().id ||
                    before.firstOrNull()?.assets != next.first().assets) {
                    past.clear()
                    future.clear()
                }
                if(before.firstOrNull()?.id!=next.first().id) { arm=-1; playRange=PlayRange() }
                items = next
                afterSave()
                missing = lost
                dirty = false
                message = if (recovered) "Recovered the previous backup. Review it and tap Save." else success
                if(lost.isNotEmpty()) message=(message+" Relink ${lost.size} missing or damaged files in Projects.").trim()
                recording?.warning?.takeIf { it.isNotBlank() }?.let { message+=" $it" }
                recovered = false
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message = "Project operation failed. " + (e.message ?: "Check storage and file format.")
                if(recording?.folder?.listFiles()?.any { it.extension=="wav" }==true) message+=" Open Recording and select Recover on the destination track."
            } finally {
                recording=null
                busy = false
            }
        }
    }

    fun verifyMedia() {
        val project=current
        background({ store.damagedMedia(project) }) { damaged ->
            missing=damaged
            message=if(damaged.isEmpty()) "Verified ${project.assets.size} media files."
                else "${damaged.size} missing or damaged. Relink the original files in Project media."
        }
    }

    fun save() = transaction("Saved on this device.") { it }
    fun create(p: Project) = transaction("Created ${p.name}") { listOf(p) + it }
    fun open(p: Project) = transaction("") { listOf(p) + (it - p) }
    fun remove() = transaction("Project deleted.") { it.drop(1).ifEmpty { listOf(Project()) } }
    fun update(p: Project) = transaction("Changes saved.") { listOf(p) + it.drop(1) }

    fun importFile(uri: Uri) = transaction("Imported as a new project.") { old ->
        val project = requireNotNull(resolver.openInputStream(uri)).use(store::importProject)
        listOf(project) + old
    }

    fun exportFile(uri: Uri) = transaction("Portable project exported.") { old ->
        val temp = File(getApplication<Application>().cacheDir, "portable.tmp")
        try {
            temp.outputStream().use { store.export(old.first(), it) }
            requireNotNull(resolver.openOutputStream(uri, "wt")).use { output ->
                temp.inputStream().use { it.copyTo(output) }
            }
        } finally { temp.delete() }
        old
    }

    fun attach(uri: Uri, hash: String?) = transaction("Media saved.") { old ->
        val project = old.first()
        val expected = hash?.let { id -> project.assets.single { it.hash == id } }
        val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "Media"
        val next = requireNotNull(resolver.openInputStream(uri)).use {
            store.attach(project, name, it, expected)
        }
        listOf(next) + old.drop(1)
    }

    fun importSounds(uri: Uri, done: () -> Unit) = transaction("Sound pack added to project media.",afterSave=done) { old ->
        val updated = requireNotNull(resolver.openInputStream(uri)).use { store.importPack(old.first(),it) }
        listOf(updated) + old.drop(1)
    }

    fun importWaves(uris: List<Uri>, done: () -> Unit) =
        transaction("WAVs added. Choose samples in pad order to build a kit.",afterSave=done) { old ->
            require(uris.size in 1..64) { "Select up to 64 WAV files." }
            val names = uris.mapIndexed { i,uri ->
                resolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use {
                    if(it.moveToFirst()) it.getString(0) else null
                } ?: "Sample ${i+1}"
            }
            val next = store.importWaves(old.first(),names) { requireNotNull(resolver.openInputStream(uris[it])) }
            listOf(next) + old.drop(1)
        }

    fun exportSounds(uri: Uri, selected: List<String>? = null) = transaction("WAV pack exported.") { old ->
        val temp = File.createTempFile("pack-", ".zip", getApplication<Application>().cacheDir)
        try {
            temp.outputStream().use { store.exportPack(old.first(),it,selected) }
            requireNotNull(resolver.openOutputStream(uri,"wt")).use { dest ->
                temp.inputStream().use { it.copyTo(dest) }
            }
        } finally { temp.delete() }
        old
    }

    suspend fun previewSound(project: Project, sound: Sound): ShortArray {
        if (sound.drum < 0) return renderPreview(project,sound.patch ?: samplePatch(requireNotNull(sound.asset)),
            Note(0,PPQ,sound.key))
        return withContext(Dispatchers.IO) {
            val bytes = getApplication<Application>().assets.open("drums/${sound.drum}.wav").use { it.readBytes() }
            // Our generated WAVs are mono PCM16 at 24 kHz with a canonical 44-byte header.
            val data = java.nio.ByteBuffer.wrap(bytes,44,bytes.size-44)
                .order(java.nio.ByteOrder.LITTLE_ENDIAN).asShortBuffer()
            ShortArray(data.remaining()*4) { (data[it/4].toInt()/2).toShort() }
        }
    }

    fun useSound(sound: Sound, row: Int, loaded: () -> Unit) {
        if (sound.drum < 0) {
            val a = current.arrangement
            arrange(a.replace(row,a.tracks[row].copy(patch = sound.patch ?: samplePatch(requireNotNull(sound.asset)))))
            loaded()
            return
        }
        transaction("Loaded ${sound.name} at C2. The WAV is available in project media.",afterSave=loaded) { old ->
            val p = old.first()
            val bytes = getApplication<Application>().assets.open("drums/${sound.drum}.wav").use { it.readBytes() }
            val hash = java.security.MessageDigest.getInstance("SHA-256").digest(bytes)
                .joinToString("") { "%02x".format(it) }
            val next = if (p.assets.any { it.hash == hash }) p else
                store.attach(p,sound.name+".wav",bytes.inputStream())
            val a = next.arrangement
            val patch = samplePatch(next.assets.first { it.hash == hash })
            listOf(next.copy(arrangement = a.replace(row,a.tracks[row].copy(patch = patch, frozen = "")))) + old.drop(1)
        }
    }

    private fun samplePatch(asset: Asset) = Patch(Instrument.ATLAS,
        mapOf(Param.ATTACK to 0, Param.SUSTAIN to 100, Param.CUTOFF to 100),
        listOf(Zone(asset.hash,root = 36)))

    fun shareTrack(index:Int,ready:(Uri)->Unit) {
        val project=current
        val context=getApplication<Application>()
        background({
            val dir=File(context.cacheDir,"shared-audio")
            check(dir.isDirectory || dir.mkdirs())
            dir.listFiles()?.filter { it.lastModified()<System.currentTimeMillis()-86400000L }?.forEach { it.delete() }
            val file=File.createTempFile("track-${index+1}-",".wav",dir)
            try {
                store.bounce(project,index,file)
                androidx.core.content.FileProvider.getUriForFile(context,context.packageName+".audio",file)
            } catch(e:Exception) { file.delete(); throw e }
        },ready)
    }

    fun loadModule(uri:Uri,module:ModuleSpec,ready:(ModulePreset)->Unit) = background({
        try { requireNotNull(resolver.openInputStream(uri)).use { ModulePreset.decode(it,module) } }
        catch(e:Exception) { error("Cannot open this preset for ${module.title}. Check its type and version.") }
    },ready)

    fun saveModule(uri:Uri,preset:ModulePreset) = background({
        requireNotNull(resolver.openOutputStream(uri,"wt")).use { it.write(preset.encode()) }
    }) { message="Preset exported." }

    fun renderTrack(index: Int, uri: Uri?) = transaction(if(uri==null) "Frozen to project media." else "Dry track exported.") { old ->
        val project=old.first()
        val t=project.arrangement.tracks[index]
        val temp=File(getApplication<Application>().cacheDir,"bounce.tmp")
        try {
            store.bounce(project,index,temp)
            if(uri!=null) {
                requireNotNull(resolver.openOutputStream(uri,"wt")).use { dst ->
                    temp.inputStream().use { it.copyTo(dst) }
                }
                old
            } else {
                val hash=java.security.MessageDigest.getInstance("SHA-256")
                temp.inputStream().use { input ->
                    val buf=ByteArray(32768)
                    while(true) {
                        val n=input.read(buf)
                        if(n<0) break
                        hash.update(buf,0,n)
                    }
                }
                val id=hash.digest().joinToString("") { "%02x".format(it) }
                val next=if(project.assets.any { it.hash==id }) project else
                    temp.inputStream().use { store.attach(project,t.name+" freeze.wav",it) }
                listOf(next.copy(arrangement=next.arrangement.replace(index,t.copy(frozen=id))))+old.drop(1)
            }
        } finally { temp.delete() }
    }

    var performance by mutableStateOf<Performance?>(null)
    var waveEditor by mutableStateOf<WaveSession?>(null)
    private fun editTemp()=File.createTempFile("wave-edit-",".wav",getApplication<Application>().cacheDir)

    fun openWave(asset: Asset?, row: Int = -1, clip: Int = -1) = background({
        val temp=if(asset==null) editTemp() else null
        try {
            val file=if(asset!=null) store.mediaFile(asset) else requireNotNull(temp).also { f ->
                getApplication<Application>().assets.open("drums/11.wav").use { input ->
                    f.outputStream().use { input.copyTo(it) }
                }
            }
            WaveSession(asset?.name ?: "Crash 1.wav",row,clip,WaveState(AudioBuffer.load(file),asset?.let(::sampleMap) ?: analyzeSample(file)))
        } finally { temp?.delete() }
    }) { waveEditor=it }

    fun editWave(session: WaveSession, transform: () -> AudioBuffer) = background({
        val buffer=transform()
        val file=editTemp()
        try {
            buffer.save(file)
            WaveState(buffer,analyzeSample(file))
        } finally { file.delete() }
    }) { session.commit(it) }

    fun saveWave(session: WaveSession,title: String,cuts: List<Int>,replace: Boolean,loop: Boolean) {
        val pcm=session.current.buffer
        transaction("Saved to project media.",afterSave={waveEditor=null}) { old ->
            val original=old.first()
            var p=original
            val file=editTemp()
            try {
                val ranges=(listOf(0)+cuts+pcm.frames).zipWithNext()
                for((index,range) in ranges.withIndex()) {
                    val part=if(cuts.isEmpty()) pcm else pcm.section(range.first,range.second)
                    part.save(file)
                    val name=title.trim()+(if(cuts.isEmpty()) "" else " - ${index+1}")+".wav"
                    val digest=java.security.MessageDigest.getInstance("SHA-256")
                    file.inputStream().use { input ->
                        val bytes=ByteArray(32768)
                        while(true) {
                            val n=input.read(bytes)
                            if(n<0) break
                            digest.update(bytes,0,n)
                        }
                    }
                    val hash=digest.digest().joinToString("") { "%02x".format(it) }
                    if(p.assets.none { it.hash==hash }) {
                        require(p.assets.size<64) { "Project has no free WAV slots." }
                        p=file.inputStream().use { store.attach(p,name,it) }
                    }
                    if(replace) {
                        require(cuts.isEmpty())
                        val a=p.arrangement
                        val t=a.tracks[session.row]
                        val c=t.clips[session.clip]
                        val duration=Wave.inspect(file).steps(p.bpm)
                        val replacement=c.copy(source=hash,offset=0,reverse=false,loop=loop,
                            length=if(loop) c.length else duration)
                        val clips=t.clips.toMutableList().apply { set(session.clip,replacement) }
                        p=p.copy(arrangement=a.replace(session.row,t.copy(clips=clips,frozen="")))
                    }
                }
                require(replace || p.assets.size>original.assets.size) { "Identical audio already exists in project media." }
                listOf(p)+old.drop(1)
            } finally { file.delete() }
        }
    }
}
