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
    val pattern=layout.rack.patterns[layout.rack.chain.first()]
    val hasDrums=pattern.lanes.any { it.isNotEmpty() } && !layout.rack.bypass
    if(tracks.isEmpty() && !hasDrums) return
    Canvas(Modifier.fillMaxWidth().height(62.dp)) {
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
internal fun StartScreen(library:Library,wide:Boolean,stop:()->Unit,add:()->Unit,
                         go:(Workspace)->Unit,projects:(String)->Unit) {
    val p=library.current
    val hero=@Composable {
        Column(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(lerp(Panel,Mint,.14f),
            Panel,lerp(Panel,Lilac,.12f))),RoundedCornerShape(22.dp)).padding(20.dp),
            verticalArrangement=Arrangement.spacedBy(12.dp)) {
            Label(if(library.dirty) "SAVING…" else "CURRENT PROJECT")
            Text(p.name,fontSize=28.sp,fontWeight=FontWeight.Bold,maxLines=2,overflow=TextOverflow.Ellipsis)
            Text("${p.bpm} BPM   ·   ${p.beats}/4   ·   ${p.arrangement.tracks.size} tracks",color=Mist)
            SessionPreview(p.arrangement)
            Tools {
                Button(add) { Icon(Icons.Default.Add,null); Text("Add track") }
                TextButton({go(Workspace.Arrange)}) { Text("Open timeline") }
            }
        }
    }
    val shortcuts=@Composable {
        Column(verticalArrangement=Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                Shortcut(Modifier.weight(1f),"New project",Icons.Default.Add,Mint) { projects("New project") }
                Shortcut(Modifier.weight(1f),"Templates",Icons.Default.Star,Lilac) { projects("Templates") }
            }
            Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                Shortcut(Modifier.weight(1f),"Songwriter",Icons.Default.Edit,Lilac) { projects("Write") }
                Shortcut(Modifier.weight(1f),"Export",Icons.AutoMirrored.Filled.Send,Mint) { stop(); projects("Export") }
            }
        }
    }
    Tools {
        Text("Studio",fontSize=26.sp,fontWeight=FontWeight.Bold)
        Tool("Projects") { projects("") }
        Guide()
    }
    if(wide) Row(horizontalArrangement=Arrangement.spacedBy(16.dp)) {
        Box(Modifier.weight(1f)) { hero() }
        Box(Modifier.weight(1f)) { shortcuts() }
    } else { hero(); shortcuts() }
    Label("RECENT PROJECTS")
    if(library.items.size==1) Text("Open Projects to import an existing session.",color=Mist)
    library.items.drop(1).take(4).forEach { item ->
        Surface(onClick={stop(); library.open(item)},shape=RoundedCornerShape(14.dp),color=Panel) {
            Row(Modifier.fillMaxWidth().padding(16.dp),verticalAlignment=Alignment.CenterVertically) {
                Icon(Icons.Default.Menu,null,tint=Mint)
                Text(item.name,Modifier.weight(1f).padding(horizontal=10.dp),maxLines=1,overflow=TextOverflow.Ellipsis)
                Text("${item.bpm} BPM",color=Mist)
            }
        }
    }
}

@Composable
private fun Shortcut(modifier:Modifier,label:String,icon:ImageVector,tint:Color,action:()->Unit) {
    Surface(onClick=action,modifier=modifier,shape=RoundedCornerShape(16.dp),color=Panel) {
        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Icon(icon,null,tint=tint)
            Text(label,fontWeight=FontWeight.SemiBold)
        }
    }
}
