package studio.pocket

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.util.Locale

@Composable
internal fun Writer(library:Library,seconds:Long,back:()->Unit) {
    val p=library.current
    val book=p.writing
    var tab by rememberSaveable { mutableIntStateOf(0) }
    fun save(value:Notebook) { library.edit(library.current.copy(writing=value)) }
    val export=rememberLauncherForActivityResult(CreateDocument("text/plain")) { if(it!=null) library.exportText(it) }
    Tools {
        Tool("Back",click=back)
        Text("Songwriter",style=MaterialTheme.typography.titleLarge)
        Tool("Export text") { export.launch(p.name.replace('/','_')+".txt") }
    }
    Block {
        Label(if(library.dirty) "SAVING…" else "SAVED  /  "+p.name)
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(book.title,{save(book.copy(title=it.take(120)))},Modifier.weight(1f),singleLine=true,label={Text("Song title")})
            OutlinedTextField(book.artist,{save(book.copy(artist=it.take(120)))},Modifier.weight(1f),singleLine=true,label={Text("Artist")})
        }
        Tools {
            listOf("Lyrics","Song notes","Rhymes").forEachIndexed { i,name ->
                FilterChip(tab==i,{tab=i},{Text(name)})
            }
        }
        val stamp=String.format(Locale.ROOT,"%02d:%02d",seconds/60,seconds%60)
        val body=when(tab) { 0->book.lyrics; 1->book.notes; else->book.rhymes }
        fun edit(value:String) {
            if(value.length<=20000) save(when(tab) {
                0->book.copy(lyrics=value)
                1->book.copy(notes=value)
                else->book.copy(rhymes=value)
            })
        }
        Tools {
            val sections=if(tab==0) listOf("Verse","Chorus","Hook","Bridge") else emptyList()
            (listOf(stamp)+sections).forEach { name ->
                val addition=(if(body.isEmpty() || body.endsWith('\n')) "" else "\n")+"[$name]"+if(name==stamp) " " else "\n"
                Tool("+ $name",body.length+addition.length<=20000) { edit(body+addition) }
            }
        }
        key(tab) {
            OutlinedTextField(body,::edit,Modifier.fillMaxWidth(),minLines=6,maxLines=15,
                placeholder={Text(listOf("Write your lyrics…","Ideas and time cues…","Collect rhymes…")[tab])},
                supportingText={Text("${body.length} / 20000")})
        }
    }
}

@Composable
internal fun Templates(library:Library,stop:()->Unit,back:()->Unit) {
    Tools { Tool("Back",click=back); Text("New from template",style=MaterialTheme.typography.titleLarge) }
    Text("Choose a starting point to create a separate project.")
    Session.entries.forEach { item ->
        val p=remember(item) { item.create() }
        val layout=p.arrangement
        Block {
            Tool(item.label) { stop(); library.create(p); back() }
            if (item in beatStarters) Text("Press Play, then open Create to edit the beat.")
            if (item == Session.VOCAL) Text("Connect headphones and open Record to capture a take.")
            if (item == Session.EMPTY) Text("Open Create and tap Quick beat to start a loop.")
            Text("${item.tempo} BPM  ·  "+if(layout.rack.triggers().isNotEmpty()) "Editable drum pattern"
                else layout.tracks.joinToString(" · ") { it.name },color=Mist)
        }
    }
}

private val lessons=listOf(
    "Create a session" to "From Home, choose New project or Templates. Changes save locally. Use Save as to keep a separate version.",
    "Choose an instrument" to "Stop playback. In Arrange, select a track and open Instruments. Preview a preset and assign it to the track.",
    "Program drums" to "Open Create and tap Quick beat or Styles. Tap steps on Kick, Snare and Hat rows. Press Play to hear the loop. Tap a lit step again to remove it.",
    "Write a melody" to "Choose Arrange, then + Pattern. Select the clip and open the Piano Roll. Tap grid cells to add notes. Higher rows raise pitch.",
    "Build chords" to "Select one note in the Piano Roll, tap Chord and choose Major or Minor. Undo removes the added tones.",
    "Arrange a song" to "Select a Playlist clip and choose Duplicate. Add markers to name your sections. In Projects, open Songwriter to write against playback.",
    "Record a take" to "Connect headphones. Stop playback, tap the red Record button, choose the destination and grant microphone access when prompted.",
    "Shape the sound" to "Open Mix and choose Channels. Select a strip and open its inserts. Start with one effect and compare it with bypass.",
    "Balance tracks" to "Play the busiest section. Adjust channel levels and pan. Check the master meter and lower levels if peaks clip.",
    "Export" to "Choose Home, then Export. Choose WAV and Master for a mix or Desktop ZIP for stems. Tap Save file and pick a folder."
)

@Composable
internal fun Guide() {
    var index by rememberSaveable { mutableIntStateOf(-1) }
    Tool("Guide") { index=0 }
    if(index<0) return
    val (title,body)=lessons[index]
    AlertDialog(onDismissRequest={index=-1},title={Text(title)},text={
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Label("STEP ${index+1} OF ${lessons.size}")
            Text(body,Modifier.padding(top=12.dp))
        }
    },confirmButton={
        Button({ index=if(index==lessons.lastIndex) -1 else index+1 }) {
            Text(if(index==lessons.lastIndex) "Finish" else "Next")
        }
    },dismissButton={
        Row {
            TextButton({index=-1}) { Text("Close") }
            if(index>0) TextButton({index--}) { Text("Previous") }
        }
    })
}
