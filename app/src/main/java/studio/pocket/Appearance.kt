package studio.pocket

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog

internal data class Palette(val name:String,val base:Long,val surface:Long,val accent:Long)
internal val themes=listOf(
    Palette("Studio Dark",0x0D1016,0x1B202A,0x69F5C3),
    Palette("Studio Light",0xEFF3F8,0xFFFFFF,0x005951),
    Palette("Midnight Blue",0x071124,0x122340,0x7ACBFF),
    Palette("Purple Neon",0x130C21,0x291A40,0xE2A5FF),
    Palette("Forest Green",0x081911,0x173426,0xA7F79B),
    Palette("Retro Gameboy",0x101D12,0x233523,0xD3F481),
    Palette("PlayStation Retro",0x191B27,0x303446,0x5BFAE7),
    Palette("Orange Studio",0x191411,0x33261F,0xFFB363),
    Palette("Red and Black",0x080708,0x241517,0xFF808C),
    Palette("Ice Blue",0x0B1820,0x18303F,0xA6F4FF),
    Palette("Gold and Black",0x090909,0x27231B,0xFFDB76),
    Palette("AMOLED Black",0,0x101010,0x65F2B7)
)
private fun rgb(v:Long)=Color(0xff000000L or v)
internal fun readable(a:Color,b:Color):Boolean {
    val x=a.luminance()
    val y=b.luminance()
    return (maxOf(x,y)+.05f)/(minOf(x,y)+.05f)>=4.5f
}
internal object Look {
    lateinit var prefs:SharedPreferences
    var theme by mutableStateOf(themes.first())
    var custom by mutableStateOf("")
    var size by mutableIntStateOf(100)
    var font by mutableIntStateOf(100)
    var random by mutableStateOf(false)
    fun load(context:Context) {
        prefs=context.getSharedPreferences("appearance",Context.MODE_PRIVATE)
        random=prefs.getBoolean("random",false)
        theme=if(random) themes.random() else themes.firstOrNull { it.name==prefs.getString("theme","") }?:themes.first()
        custom=prefs.getString("accent","").orEmpty()
        size=prefs.getInt("size",100)
        font=prefs.getInt("font",100)
    }
    fun save() {
        prefs.edit().putString("theme",theme.name).putString("accent",custom)
            .putInt("size",size).putInt("font",font).putBoolean("random",random).apply()
    }
}

internal val Panel get()=rgb(Look.theme.surface)
internal val Ink get()=rgb(Look.theme.base)
private val light get()=Look.theme==themes[1]
internal val Mist get()=if(light) rgb(0x465466) else rgb(0xBFC9D9)
internal val Lilac get()=if(light) rgb(0x60429E) else rgb(0xC7B5FF)
private fun accent(hex:String)=hex.takeIf { it.matches(Regex("[0-9A-Fa-f]{6}")) }
    ?.toLong(16)?.let(::rgb)?.takeIf { readable(it,Panel) && readable(it,Ink) }
internal val Mint get()=accent(Look.custom)?:rgb(Look.theme.accent)

@Composable
internal fun StudioTheme(content:@Composable ()->Unit) {
    val density=LocalDensity.current
    val scheme=if(light) lightColorScheme() else darkColorScheme()
    CompositionLocalProvider(LocalDensity provides Density(density.density*Look.size/100f,density.fontScale*Look.font/100f)) {
        MaterialTheme(colorScheme=scheme.copy(primary=Mint,onPrimary=Ink,background=Ink,surface=Panel,
            secondary=Lilac,onSecondary=Ink),content=content)
    }
}

@Composable
internal fun Appearance() {
    var open by rememberSaveable { mutableStateOf(false) }
    Tool("Appearance") { open=true }
    if(!open) return
    Dialog({open=false}) {
        Surface(shape=MaterialTheme.shapes.large) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Tools {
                    Text("Appearance",style=MaterialTheme.typography.titleLarge)
                    TextButton({open=false}) { Text("Done") }
                }
                var menu by remember { mutableStateOf(false) }
                Box {
                    Button({menu=true}) { Text(Look.theme.name+"  ▾") }
                    DropdownMenu(menu,{menu=false}) {
                        themes.forEach { p ->
                            DropdownMenuItem({Text(p.name)},{
                                Look.theme=p; Look.custom=""; Look.save(); menu=false
                            },leadingIcon={ Box(Modifier.size(22.dp).background(rgb(p.accent)).border(1.dp,Mist)) })
                        }
                    }
                }
                FilterChip(Look.random,{Look.random=!Look.random; Look.save()},{Text("Random theme at launch")})
                var color by rememberSaveable(Look.theme.name) { mutableStateOf(Look.custom) }
                val invalid=color.isNotEmpty() && accent(color)==null
                OutlinedTextField(color,{
                    color=it.removePrefix("#").take(6)
                    if(color.isEmpty() || accent(color)!=null) { Look.custom=color; Look.save() }
                },singleLine=true,isError=invalid,label={Text("Accent · RGB hex")})
                if(invalid) Text("Use six hex digits with at least 4.5:1 contrast.")
                Label("CONTROL SIZE")
                Tools {
                    listOf("Compact","Default","Large").forEachIndexed { i,label ->
                        val value=listOf(90,100,112)[i]
                        FilterChip(Look.size==value,{ Look.size=value; Look.save() },{Text(label)})
                    }
                }
                Text("Text size · ${Look.font}%")
                Slider(Look.font.toFloat(),{ Look.font=it.toInt() },valueRange=90f..130f,steps=7,onValueChangeFinished={Look.save()})
                TextButton({
                    Look.theme=themes.first(); Look.custom=""; color=""; Look.size=100
                    Look.font=100; Look.random=false; Look.save()
                }) { Text("Restore defaults") }
            }
        }
    }
}
