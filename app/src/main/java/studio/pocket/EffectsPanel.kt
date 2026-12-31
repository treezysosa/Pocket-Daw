package studio.pocket

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

@Composable
internal fun EffectsPanel(library: Library, open: Boolean, channel: Int? = null, close: () -> Unit) {
    val song = library.current.arrangement
    val strip = channel?.let(song::strip)
    val fx = strip?.effects ?: song.effects
    val chain = fx.inserts
    var selected by rememberSaveable { mutableIntStateOf(0) }
    var picking by rememberSaveable { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    val index = selected.coerceIn(0,chain.lastIndex.coerceAtLeast(0))
    fun store(next: Effects) = library.arrange(if(channel==null) song.copy(effects=next) else song.withStrip(channel,requireNotNull(strip).copy(effects=next)))
    fun change(items: List<Insert>) = store(fx.copy(inserts = items))
    BackHandler { if (picking) picking=false else close() }
    Tools {
        Tool("‹ Mixer",click = close)
        Text(if (channel==null) "Playlist effects" else song.channelName(channel)+" inserts",fontWeight = FontWeight.Bold,fontSize = 21.sp)
        Text("${chain.size} / 8",color = Mint)
    }
    Text(if(channel==null) "The rack and metronome bypass this stage." else "Inserts run in order before this fader.")
    Tools {
        Tool("Add effect",!open && chain.size<8) { picking=true }
        chain.forEachIndexed { i,slot ->
            Tool("${if (i==index) "● " else ""}${i+1}  ${slot.type.name}${if (slot.enabled) "" else " · off"}") {
                selected=i
                picking=false
            }
        }
    }
    if (picking && !open && chain.size<8) {
        var group by rememberSaveable { mutableIntStateOf(0) }
        val groups = listOf("Dynamics","EQ","Space","Motion","Creative")
        val ranges = listOf(1..10,11..16,17..24,25..30,31..processors.size)
        Tools {
            groups.forEachIndexed { i,name -> Tool(if (i==group) "✓ $name" else name) { group=i } }
        }
        ranges[group].chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth()) {
                pair.forEach { id ->
                    Box(Modifier.weight(1f)) {
                        Tool(processors[id-1].name) {
                            selected=chain.size
                            change(chain+Insert.default(id))
                            picking=false
                        }
                    }
                }
            }
        }
        Tool("Cancel") { picking=false }
        return
    }
    if (chain.isEmpty()) {
        if (open) Text("Stop playback to add an effect.")
        return
    }
    val slot = chain[index]
    fun update(next: Insert) = change(chain.toMutableList().apply { set(index,next) })
    fun move(to: Int) {
        change(chain.toMutableList().apply { add(to,removeAt(index)) })
        selected=to
    }
    key(index,slot.id) {
        val advanced = LocalAdvanced.current
        var detailed by rememberSaveable(advanced) { mutableStateOf(advanced) }
        Block {
            Tools {
                Text(slot.type.name,fontSize = 20.sp,fontWeight = FontWeight.Bold)
                Tool(if (slot.enabled) "Bypass" else "Enable") { update(slot.copy(enabled = !slot.enabled)) }
                Tool("Reset") { update(Insert.default(slot.id)) }
                Tool(if (detailed) "Fewer controls" else "More controls") { detailed = !detailed }
            }
            when(slot.id) {
                10 -> Text("Sidechain source · "+song.channelName(strip?.key ?: RACK_BUS))
                23 -> Text("Beat divisions cap at 990 ms.")
                35 -> Text("Speed falls on each beat and resets on the next beat.")
                40 -> Text("Chromatic tuning for a single clear voice, approximately 65–1050 Hz.")
            }
            Tools {
                Label("PRESETS")
                val factory = Insert.default(slot.id)
                Tool("Subtle") { update(factory.copy(wet = factory.wet/2)) }
                Tool("Full") { update(factory.copy(wet = 100)) }
                Tool("Save preset",fx.presets.size < 128) { saving=true }
            }
            val saved = fx.presets.filterValues { it.id==slot.id }
            if (saved.isNotEmpty()) Tools {
                saved.forEach { (name,value) ->
                    Tool(name) { update(value) }
                    if (detailed) Tool("Delete $name") { store(fx.copy(presets = fx.presets-name)) }
                }
            }
            Knob(slot.type.first,slot.amount) { update(slot.copy(amount=it)) }
            Knob("Wet %",slot.wet) { update(slot.copy(wet=it)) }
            if (!detailed && slot.beats>0) Text("Automation active · ${slot.beats} beats")
            if (detailed) {
                Knob(slot.type.second,slot.tone) { update(slot.copy(tone=it)) }
                Tool(if (slot.beats==0) "Automate first control" else "Disable ramp") {
                    update(slot.copy(beats=if (slot.beats==0) 8 else 0, target=if (slot.target==slot.amount) (slot.amount+50)%101 else slot.target))
                }
                if (slot.beats>0) {
                    Knob("Target",slot.target) { update(slot.copy(target=it)) }
                    Knob("Beats from song start",slot.beats,1..128) { update(slot.copy(beats=it)) }
                }
            }
        }
        if (!open) Tools {
            Tool("Earlier",index>0) { move(index-1) }
            Tool("Later",index<chain.lastIndex) { move(index+1) }
            Tool("Remove") { change(chain.filterIndexed { i,_ -> i!=index }) }
        }
        if (saving) Editor("Save effect preset",{saving=false}) {
            var name by remember { mutableStateOf("") }
            OutlinedTextField(name,{name=it.take(40)},label={Text("Preset name")})
            Tool("Save",name.isNotBlank() && name.trim() !in fx.presets) {
                store(fx.copy(presets = fx.presets+(name.trim() to slot)))
                saving=false
            }
        }
    }
}

@Composable
private fun Knob(label: String, value: Int, bounds: IntRange = 0..100, commit: (Int) -> Unit) {
    var draft by remember(value) { mutableIntStateOf(value) }
    Text("$label   $draft",color=Mint)
    Slider(draft.toFloat(),{draft=it.roundToInt()},valueRange=bounds.first.toFloat()..bounds.last.toFloat(),
        onValueChangeFinished={commit(draft)})
}
