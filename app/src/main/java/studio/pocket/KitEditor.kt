package studio.pocket

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.io.*

internal val padSaver = Saver<List<Zone>, ByteArray>(
    save = { pads ->
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { out ->
            out.writeInt(pads.size)
            pads.forEach { it.write(out) }
        }
        bytes.toByteArray()
    },
    restore = { bytes ->
        DataInputStream(bytes.inputStream()).use { input ->
            List(input.readInt()) { Zone.read(input) }
        }
    }
)

@Composable
internal fun KitEditor(
    project: Project, pads: List<Zone>, title: String, rename: (String) -> Unit,
    change: (List<Zone>) -> Unit, play: (Int) -> Unit, close: () -> Unit
) {
    var selected by rememberSaveable { mutableIntStateOf(0) }
    val i = selected.coerceIn(pads.indices)
    val pad = pads[i]
    fun update(next: Zone) = change(pads.toMutableList().apply { set(i, next) })
    fun move(to: Int) {
        change(pads.toMutableList().apply { add(to, removeAt(i)) })
        selected = to
    }
    Editor("Edit kit", close, "Done") {
        Text("Tap to select and preview. Load kit applies your edits.")
        repeat(4) { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(4) { col ->
                    val slot = row*4 + col
                    FilledTonalButton(
                        onClick = { selected = slot; play(slot) },
                        enabled = slot in pads.indices,
                        modifier = Modifier.weight(1f).heightIn(min=48.dp),
                        contentPadding = PaddingValues(0.dp)
                    ) { Text(if(slot==i) "✓ ${slot+1}" else "${slot+1}") }
                }
            }
        }
        val file = project.assets.firstOrNull { it.hash == pad.sample }
        Text("${pitchLabel(36+i)} · ${file?.name?.substringAfterLast('/') ?: "Missing WAV"}",color=Mint)
        Tools {
            Tool("Earlier",i>0) { move(i-1) }
            Tool("Later",i<pads.lastIndex) { move(i+1) }
            Tool("Duplicate",pads.size<16) {
                change(pads.toMutableList().apply { add(i+1,pad) })
                selected=i+1
            }
            Tool("Remove",pads.size>1) {
                change(pads.filterIndexed { index,_ -> index!=i })
                selected=minOf(i,pads.lastIndex-1)
            }
        }
        OutlinedTextField(title,{ rename(it.take(40)) },singleLine=true,
            label={ Text("Optional preset name") })
        kitNameError(project,title)?.let { Text(it,color=MaterialTheme.colorScheme.error) }
        Tools {
            Tool(if(pad.reverse) "Reverse on" else "Reverse off") { update(pad.copy(reverse=!pad.reverse)) }
            Tool("Reset pad") { update(Zone(sample=pad.sample)) }
        }
        key(i) {
            Control("Pitch · semitones",pad.tune,-36..36) { update(pad.copy(tune=it)) }
            Control("Level",pad.level,0..150) { update(pad.copy(level=it)) }
            Control("Pan",pad.pan,-100..100) { update(pad.copy(pan=it)) }
            Control("Choke group",pad.choke,0..16) { update(pad.copy(choke=it)) }
        }
        Text("Pads in the same nonzero group stop each other during performance.")
    }
}

internal fun kitNameError(project: Project, title: String): String? = when {
    title.isBlank() -> null
    title.trim() in project.arrangement.presets -> "Choose an unused preset name."
    project.arrangement.presets.size >= 64 -> "Preset slots full. Clear the name to load without saving."
    else -> null
}
