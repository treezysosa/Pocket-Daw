package studio.pocket

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*

internal enum class Workspace { Home,Create,Arrange,Mix,Record,Settings,Projects }
internal val mainTabs=Workspace.entries.take(5)

@Composable
internal fun TabIcon(tab:Workspace) {
    val drawColor=LocalContentColor.current
    when(tab) {
        Workspace.Home -> Icon(Icons.Default.Home,null)
        Workspace.Create -> RackIcon()
        Workspace.Arrange -> Canvas(Modifier.size(24.dp)) {
            val x=size.width/24
            listOf(2 to 12,8 to 14,2 to 8).forEachIndexed { i,(left,width) ->
                drawRoundRect(drawColor,Offset(left*x,(3+i*7)*x),Size(width*x,4*x),CornerRadius(x))
            }
        }
        Workspace.Mix -> Canvas(Modifier.size(24.dp)) {
            val x=size.width/24
            listOf(8,16,6).forEachIndexed { i,h ->
                val left=(5+7*i)*x
                drawLine(drawColor,Offset(left,2*x),Offset(left,22*x),2*x)
                drawRoundRect(drawColor,Offset(left-3*x,h*x),Size(6*x,4*x),CornerRadius(x))
            }
        }
        Workspace.Record -> Canvas(Modifier.size(24.dp)) {
            drawCircle(drawColor,size.width*.42f,style=androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
            drawCircle(Color(0xffff657e),size.width*.24f)
        }
        else -> Unit
    }
}

@Composable
private fun SessionPreview(layout:SongLayout) {
    val tracks=remember(layout.tracks) { layout.tracks.filter { it.clips.isNotEmpty() }.take(5) }
    val end=remember(tracks) { tracks.maxOfOrNull { t -> t.clips.maxOf { it.end } } ?: 1 }
    val pattern=remember(layout.rack) {
        layout.rack.chain.asSequence().map { layout.rack.patterns[it] }
            .firstOrNull { p -> p.lanes.any { lane -> lane.keys.any { it < p.size } } }
    }
    val hasDrums=pattern != null && !layout.rack.bypass
    if(tracks.isEmpty() && !hasDrums) return
    Canvas(Modifier.fillMaxWidth().height(68.dp).semantics {
        contentDescription = "Project overview, ${tracks.size} populated tracks shown" +
            if (hasDrums) ", drum pattern" else ""
    }) {
        val rows=tracks.size+if(hasDrums) 2 else 0
        val h=size.height/rows
        repeat(rows) { r ->
            drawRoundRect(Mist.copy(.1f),Offset(0f,r*h),Size(size.width,h*.78f),CornerRadius(4f))
        }
        tracks.forEachIndexed { i,t ->
            t.clips.forEach { c ->
                drawRoundRect(colors[t.color].copy(if(t.mute || c.muted) .35f else .96f),
                    Offset(c.start.toFloat()/end*size.width,i*h),
                    Size((c.length.toFloat()/end*size.width-2).coerceAtLeast(1f),h*.78f),CornerRadius(4f))
            }
        }
        if(hasDrums) pattern.lanes.forEachIndexed { i,lane ->
            val step=size.width/pattern.size
            lane.keys.filter { it<pattern.size }.forEach {
                drawRoundRect(if(i%2==0) Mint else Lilac,Offset(step*it,(tracks.size+i%2)*h),
                    Size(step*.76f,h*.78f),CornerRadius(3f))
            }
        }
    }
}

@Composable
internal fun StartScreen(library:Library,wide:Boolean,mode:StudioMode,switch:()->Unit,
                         audio:()->Unit,midi:()->Unit,stop:()->Unit,add:()->Unit,
                         go:(Workspace)->Unit,projects:(String)->Unit,launch:(HomeTool)->Unit) {
    val p=library.current
    val hero=@Composable {
        Column(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(lerp(Panel,Mint,.14f),
            Panel,lerp(Panel,Lilac,.12f))),RoundedCornerShape(22.dp)).padding(20.dp),
            verticalArrangement=Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Label(mode.title.uppercase())
                Spacer(Modifier.weight(1f))
                Text(if(library.dirty) "Saving…" else "Local",color=Mint,fontSize=13.sp)
            }
            Text(p.name,fontSize=28.sp,fontWeight=FontWeight.Bold,maxLines=2,overflow=TextOverflow.Ellipsis)
            Text("${p.bpm} BPM   ·   ${p.beats}/4   ·   ${p.arrangement.tracks.size} tracks",color=Mist)
            SessionPreview(p.arrangement)
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                Button(add,Modifier.weight(1f).heightIn(min=50.dp),contentPadding=PaddingValues(8.dp)) {
                    Icon(Icons.Default.Add,null); Text("Add track")
                }
                OutlinedButton({go(Workspace.Arrange)},Modifier.weight(1f).heightIn(min=50.dp),
                    contentPadding=PaddingValues(8.dp)) { Text("Open timeline") }
            }
            Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                when(mode) {
                    StudioMode.Beat -> {
                        Shortcut(Modifier.weight(1f),"Drums",null,Mint,Workspace.Create) { go(Workspace.Create) }
                        Shortcut(Modifier.weight(1f),"Import MIDI",null,Lilac,Workspace.Arrange,midi)
                    }
                    StudioMode.Song -> {
                        Shortcut(Modifier.weight(1f),"Backing WAV",null,Mint,Workspace.Arrange,audio)
                        Shortcut(Modifier.weight(1f),"Record take",null,Lilac,Workspace.Record) { go(Workspace.Record) }
                    }
                    StudioMode.Both -> {
                Shortcut(Modifier.weight(1f),"Make a beat",null,Mint,Workspace.Create) { go(Workspace.Create) }
                Shortcut(Modifier.weight(1f),"Record take",null,Lilac,Workspace.Record) { go(Workspace.Record) }
                    }
                }
            }
        }
    }
    var customize by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    if(customize) {
        var slot by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(0) }
        Editor("Home shortcuts",{customize=false},"Done") {
            Text("Pick a slot, then a tool. Choosing a pinned tool swaps the two slots.")
            Tools {
                library.shortcuts.indices.forEach { i ->
                    Tool(if(i==slot) "✓ ${i+1}" else "${i+1}") { slot=i }
                }
            }
            Text("Slot ${slot+1} · ${library.shortcuts[slot].label}",color=Mint)
            Tool("Restore defaults") { library.setHomeTools(defaultHomeTools) }
            HomeTool.entries.chunked(2).forEach { pair ->
                Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                    pair.forEach { tool ->
                        OutlinedButton({library.setHomeTools(library.shortcuts.pin(slot,tool))},
                            Modifier.weight(1f).heightIn(min=48.dp),enabled=tool!=library.shortcuts[slot],
                            contentPadding=PaddingValues(4.dp)) { Text(tool.label) }
                    }
                }
            }
        }
    }
    val shortcuts=@Composable {
        Column(verticalArrangement=Arrangement.spacedBy(10.dp)) {
            val actions=when(mode) {
                StudioMode.Beat -> listOf(HomeTool.KEYS,HomeTool.PADS,HomeTool.INSTRUMENTS,HomeTool.SAMPLES,HomeTool.TEMPLATES,HomeTool.EXPORT)
                StudioMode.Song -> listOf(HomeTool.WRITE,HomeTool.FX,HomeTool.CHANNELS,HomeTool.EXPORT)
                StudioMode.Both -> library.shortcuts
            }
            actions.chunked(2).forEach { pair ->
                Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                    pair.forEach { tool ->
                        val icon=when(tool) {
                            HomeTool.NEW -> Icons.Default.Add
                            HomeTool.WRITE -> Icons.Default.Edit
                            HomeTool.EXPORT -> Icons.AutoMirrored.Filled.Send
                            else -> Icons.Default.Star
                        }
                        val tab=when(tool) {
                            HomeTool.KEYS,HomeTool.PADS,HomeTool.INSTRUMENTS -> Workspace.Create
                            HomeTool.CHANNELS,HomeTool.MASTER,HomeTool.FX -> Workspace.Mix
                            HomeTool.SAMPLES,HomeTool.AUTOMATION -> Workspace.Arrange
                            else -> null
                        }
                        Shortcut(Modifier.weight(1f),tool.label,icon,
                            if(tool==pair.first()) Mint else Lilac,tab) { launch(tool) }
                    }
                }
            }
        }
    }
    Tools {
        Tool("Modes",click=switch)
        Tool("Projects") { projects("") }
        Guide()
        if(mode==StudioMode.Both) Tool("Customize") { customize=true }
    }
    if(wide) Row(horizontalArrangement=Arrangement.spacedBy(16.dp)) {
        Box(Modifier.weight(1f)) { hero() }
        Box(Modifier.weight(1f)) { shortcuts() }
    } else { hero(); shortcuts() }
    if(library.items.size>1) Label("RECENT PROJECTS")
    else Tool("Open project library") { projects("") }
    library.items.drop(1).take(4).forEach { item ->
        Surface(onClick={stop(); library.open(item)},shape=RoundedCornerShape(14.dp),color=Panel) {
            Row(Modifier.fillMaxWidth().padding(16.dp),verticalAlignment=Alignment.CenterVertically) {
                CompositionLocalProvider(LocalContentColor provides Mint) { TabIcon(Workspace.Arrange) }
                Text(item.name,Modifier.weight(1f).padding(horizontal=10.dp),maxLines=1,overflow=TextOverflow.Ellipsis)
                Text("${item.bpm} BPM",color=Mist)
            }
        }
    }
}

@Composable
private fun Shortcut(modifier:Modifier,label:String,icon:ImageVector?,tint:Color,tab:Workspace?=null,action:()->Unit) {
    Surface(onClick=action,modifier=modifier,shape=RoundedCornerShape(16.dp),color=Panel) {
        Row(Modifier.fillMaxWidth().heightIn(min=64.dp).padding(12.dp),
            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            CompositionLocalProvider(LocalContentColor provides tint) {
                if(tab!=null) TabIcon(tab) else Icon(requireNotNull(icon),null)
            }
            Text(label,fontWeight=FontWeight.SemiBold)
        }
    }
}

internal enum class StudioMode(val title:String,val hint:String,val target:Workspace) {
    Beat("Make A Beat","Start with drums, add a melody, then arrange.",Workspace.Create),
    Song("Record A Song","Set up a vocal take, write lyrics and mix.",Workspace.Record),
    Both("Both","Produce and record in the same project.",Workspace.Home)
}

@Composable
internal fun ModePicker(project:Project,choose:(StudioMode)->Unit) {
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(lerp(Panel,Lilac,.14f),Ink)))
        .safeDrawingPadding(),contentAlignment=Alignment.Center) {
        Column(Modifier.widthIn(max=560.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement=Arrangement.spacedBy(14.dp)) {
            Label(androidx.compose.ui.res.stringResource(R.string.app_name).uppercase())
            Text("What do you want to do?",fontSize=30.sp,lineHeight=36.sp,fontWeight=FontWeight.Bold)
            Text("${project.name}   ·   ${project.bpm} BPM",color=Mist,maxLines=2,overflow=TextOverflow.Ellipsis)
            StudioMode.entries.forEachIndexed { index,mode ->
                val accent=when(mode) { StudioMode.Beat -> Mint; StudioMode.Song -> Lilac; StudioMode.Both -> MaterialTheme.colorScheme.primary }
                Surface(onClick={choose(mode)},shape=RoundedCornerShape(20.dp),color=Panel,
                    border=BorderStroke(1.dp,accent.copy(alpha=.4f))) {
                    Row(Modifier.fillMaxWidth().padding(16.dp),verticalAlignment=Alignment.CenterVertically,
                        horizontalArrangement=Arrangement.spacedBy(14.dp)) {
                        Column(horizontalAlignment=Alignment.CenterHorizontally) {
                            Text("0${index+1}",color=accent,fontWeight=FontWeight.Bold)
                            CompositionLocalProvider(LocalContentColor provides accent) { TabIcon(mode.target) }
                        }
                        Column(Modifier.weight(1f)) {
                            Text(mode.title,fontSize=21.sp,fontWeight=FontWeight.Bold)
                            Text(mode.hint,fontSize=14.sp,color=Mist)
                        }
                        Text("›",fontSize=28.sp,color=accent)
                    }
                }
            }
            Text("Switch anytime from Home. Your project stays open.",color=Mist,fontSize=14.sp)
        }
    }
}
