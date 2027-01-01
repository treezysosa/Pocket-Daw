package studio.pocket

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

@Composable
internal fun LibraryHost(library: Library, content: @Composable () -> Unit) {
    if (library.ready) content()
    if (library.recording!=null) RecordingProgress(requireNotNull(library.recording)) else if (library.busy) Dialog({}, properties = DialogProperties(false, false)) {
        library.delivery?.let { DeliveryProgress(it) } ?: CircularProgressIndicator()
    }
    if (library.message.isNotEmpty()) {
        val dismiss = { library.message = "" }
        AlertDialog(onDismissRequest = { if (library.ready) dismiss() },
            text = { Text(library.message) },
            confirmButton = {
                if (library.ready) TextButton(dismiss) { Text("OK") }
                else TextButton({ dismiss(); library.load() }) { Text("Retry") }
            })
    }
}

@Composable
internal fun Projects(library: Library, stop: () -> Unit, seconds: Long, initial:String="") {
    val p = library.current
    var action by rememberSaveable { mutableStateOf(initial) }
    if(action=="Export") { ExportPanel(library) { action="" }; return }
    if(action=="Write") { Writer(library,seconds) { action="" }; return }
    if(action=="Templates") { Templates(library,stop) { action="" }; return }
    var title by rememberSaveable { mutableStateOf("") }
    var relink by rememberSaveable { mutableStateOf<String?>(null) }
    val importer = rememberLauncherForActivityResult(OpenDocument()) {
        if (it != null) { stop(); library.importFile(it) }
    }
    val export = rememberLauncherForActivityResult(CreateDocument("application/octet-stream")) {
        if (it != null) library.exportFile(it)
    }
    val audio = rememberLauncherForActivityResult(OpenDocument()) {
        if (it != null) library.attach(it, relink)
    }

    Tools {
        Text("Projects", fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Tool("Export") { stop(); action="Export" }
        Tool("Sample editor") { stop(); action="Wave" }
    }
    Tools {
        Tool("Songwriter") { action="Write" }
        Tool("Templates") { action="Templates" }
        if(p.assets.isNotEmpty()) Tool("Verify media",!library.busy) { library.verifyMedia() }
    }
    if(action=="Wave") Editor("Choose a WAV",{action=""}) {
        Tool("Factory crash") { action=""; library.openWave(null) }
        p.assets.forEach { asset -> Tool(asset.name,asset !in library.missing) { action=""; library.openWave(asset) } }
        Text("Attach more WAV files in Project media. Editing supports files up to 8 MiB.")
    }
    Block {
        Label(if (library.dirty) "SAVING…" else "CURRENT PROJECT")
        Text(p.name, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text("${p.bpm} BPM    ·    ${p.beats}/4    ·    ${p.assets.size} files", color = Mint)
        Row {
            Button({ library.save() }) { Text("Save") }
            TextButton({ title = (p.name.take(55) + " copy"); action = "Save as" }) { Text("Save as") }
            TextButton({ title = p.name; action = "Rename" }) { Text("Rename") }
        }
        OutlinedButton({
            export.launch(p.name.replace('/', '_') + ".psdaw")
        }, Modifier.fillMaxWidth(), enabled = library.missing.isEmpty()) { Text("Export .psdaw") }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button({ title = ""; action = "New project" }, Modifier.weight(1f)) { Text("New project") }
        OutlinedButton({ importer.launch(arrayOf("*/*")) }, Modifier.weight(1f)) { Text("Import") }
    }
    Block {
        Label("RECENT PROJECTS")
        if (library.items.size == 1) Text("Other projects will appear here.")
        library.items.drop(1).forEach { item ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(item.name, fontWeight = FontWeight.Bold)
                    Text("${item.bpm} BPM   ·   ${item.beats}/4", color = Mint)
                }
                TextButton({ stop(); library.open(item) }) { Text("Open") }
            }
        }
    }
    Block {
        Label("PROJECT MEDIA")
        Text("Attach audio for portable backups. Up to 64 files and 128 MiB total.")
        p.assets.forEach { file ->
            val missing = file in library.missing
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (missing) "Missing or damaged · ${file.name}" else file.name, Modifier.weight(1f))
                if (missing) TextButton({
                    relink = file.hash
                    audio.launch(arrayOf("*/*"))
                }) { Text("Relink") }
                if (p.arrangement.uses(file.hash)) Text("In use", color = Mint)
                else TextButton({ library.update(p.copy(assets = p.assets - file)) }) { Text("Detach") }
            }
        }
        OutlinedButton({ relink = null; audio.launch(arrayOf("audio/*")) },
            enabled = p.assets.size < 64) { Text("Attach audio") }
    }
    TextButton({ action = "Delete" }) { Text("Delete project", color = MaterialTheme.colorScheme.error) }

    if (action.isNotEmpty() && action!="Wave") {
        val deleting = action == "Delete"
        AlertDialog(onDismissRequest = { action = "" }, title = { Text(action) },
            text = {
                if (deleting) Text("Delete “${p.name}” from this device? Exported copies are kept.")
                else OutlinedTextField(title, { title = it.take(60).filterNot(Char::isISOControl) },
                    singleLine = true, label = { Text("Project name") })
            },
            dismissButton = { TextButton({ action = "" }) { Text("Cancel") } },
            confirmButton = {
                Button({
                    val name = title.trim()
                    if (action != "Rename") stop()
                    when (action) {
                        "Delete" -> library.remove()
                        "New project" -> library.create(Project(name))
                        "Save as" -> library.create(p.duplicate(name))
                        "Rename" -> library.update(p.copy(name = name))
                    }
                    action = ""
                }, enabled = deleting || title.isNotBlank()) { Text(if (deleting) "Delete" else "Confirm") }
            })
    }
}
