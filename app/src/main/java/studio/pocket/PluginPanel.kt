package studio.pocket

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun PluginPanel(library:Library,open:Boolean,exit:()->Unit) {
    BackHandler(onBack=exit)
    var scan by remember { mutableIntStateOf(0) }
    var modules by remember { mutableStateOf(emptyList<ModuleSpec>()) }
    var status by remember { mutableStateOf("Scanning…") }
    LaunchedEffect(scan) {
        val result=withContext(Dispatchers.Default) { runCatching { verifyModules(NativeEngine.scanModules()) } }
        modules=result.getOrDefault(emptyList())
        status=result.fold({"${it.size} verified · SDK 1"},{it.message ?: "Scan failed"})
    }
    Tools {
        Tool("‹ Settings",click=exit)
        Text("Plugin manager",fontSize=22.sp)
        Tool("Scan again") { modules=emptyList(); status="Scanning…"; scan++ }
        Text(status,color=Mint)
    }
    if(modules.isEmpty()) return
    val song=library.current.arrangement
    var selected by remember { mutableIntStateOf(0) }
    val row=selected.coerceIn(song.tracks.indices)
    val track=song.tracks[row]
    var menu by remember { mutableStateOf(false) }
    Tools {
        Text("Destination")
        Box {
            Tool("${row+1} · ${track.name} ▾",!open) { menu=true }
            DropdownMenu(menu,{menu=false}) {
                song.tracks.forEachIndexed { i,t ->
                    DropdownMenuItem({Text("${i+1} · ${t.name}")},{selected=i;menu=false})
                }
            }
        }
        Tool("Undo",!open && library.canUndo) { library.history(true) }
        Tool("Redo",!open && library.canRedo) { library.history(false) }
    }
    val preview=rememberPreview(library,open)
    var saving by remember { mutableStateOf<ModulePreset?>(null) }
    var loading by remember { mutableStateOf<ModuleSpec?>(null) }
    var pending by remember { mutableStateOf<ModulePreset?>(null) }
    val export=rememberLauncherForActivityResult(CreateDocument("application/octet-stream")) { uri ->
        saving?.let { if(uri!=null) library.saveModule(uri,it) }
        saving=null
    }
    val import=rememberLauncherForActivityResult(OpenDocument()) { uri ->
        loading?.let { if(uri!=null) library.loadModule(uri,it) { preset -> pending=preset } }
        loading=null
    }
    fun apply(preset:ModulePreset) {
        library.arrange(preset.apply(song,row))
        pending=null
    }
    if(pending!=null) Editor("Apply ${pending!!.spec.title} preset?",{pending=null}) {
        Text(if(pending!!.spec.voice) "Replace the instrument on ${track.name}?" else "Append an insert to ${track.name}?")
        Tool("Apply preset",!open && (pending!!.spec.voice || track.strip.effects.inserts.size<8)) { apply(pending!!) }
    }
    if(open) Text("Stop playback before changing the chain.")
    modules.forEach { m ->
        key(m.key,row) {
            val strip=song.strip(row)
            val fx=strip.effects
            val editable=!open && !library.busy
            val patch=track.patch?.takeIf { m.voice && it.kind.ordinal==m.slot }
            val instances=fx.inserts.withIndex().filter { !m.voice && it.value.id==m.slot }
            fun save(p:ModulePreset) {
                saving=p
                export.launch(m.title+".pspreset")
            }
            Block {
                Label(if(m.voice) "INSTRUMENT" else "INSERT")
                Tools {
                    Text(m.title,fontSize=23.sp,color=Mint)
                    Text("${m.category}   ·   v${m.major}.${m.minor}")
                    Tool("Import preset",editable) { loading=m; import.launch(arrayOf("*/*")) }
                }
                if(m.voice) {
                    val presets=factory(Instrument.entries[m.slot])
                    var name by remember { mutableStateOf(presets.keys.first()) }
                    val picked=presets.getValue(name)
                    Tools {
                        presets.forEach { (n,_) -> Tool(if(n==name) "✓ $n" else n) { name=n } }
                        Tool("Preview",editable) { preview(picked,Note(0,PPQ,60)) }
                        Tool("Load ${m.title}",editable) {
                            val preset=ModulePreset(m,patch=picked)
                            if(track.patch!=null) pending=preset else apply(preset)
                        }
                    }
                    if(patch!=null) Tools {
                        Text("Assigned · ${track.name}")
                        Tool("Export voice",editable) { save(ModulePreset(m,patch=patch)) }
                        Tool("Detach",editable) { library.arrange(song.replace(row,track.copy(patch=null,frozen=""))) }
                    }
                } else {
                    Tools {
                        Tool("Add ${m.title}",editable && fx.inserts.size<8) {
                            apply(ModulePreset(m,insert=Insert.default(m.slot)))
                        }
                        Text("${fx.inserts.size} / 8 inserts")
                    }
                    for((i,slot) in instances) Tools {
                        Text("Slot ${i+1}")
                        fun change(next:List<Insert>)=library.arrange(song.withStrip(row,strip.copy(effects=fx.copy(inserts=next))))
                        Tool(if(slot.enabled) "Bypass" else "Enable") {
                            change(fx.inserts.toMutableList().apply { set(i,slot.copy(enabled=!slot.enabled)) })
                        }
                        Tool("Export insert",editable) { save(ModulePreset(m,insert=slot)) }
                        Tool("Remove",editable) { change(fx.inserts.filterIndexed { index,_ -> index!=i }) }
                    }
                }
            }
        }
    }
    Text("Scan checks modules built into this app. Edit sounds in Playlist → Instruments and inserts in Mixer → Channels.")
}
