package studio.pocket

import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.google.zxing.*
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.*

@Composable
internal fun DeliveryProgress(job:DeliveryTask) {
    Surface(shape=MaterialTheme.shapes.large) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(18.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            Text(job.label,style=MaterialTheme.typography.titleLarge)
            job.invitation?.let { invite ->
                val qr=remember(invite) {
                    val m=QRCodeWriter().encode(invite.code,BarcodeFormat.QR_CODE,400,400)
                    Bitmap.createBitmap(IntArray(160000){ if(m[it%400,it/400]) -16777216 else -1 },
                        400,400,Bitmap.Config.ARGB_8888).asImageBitmap()
                }
                Image(qr,"Private pairing code",Modifier.fillMaxWidth().aspectRatio(1f))
                Text("Share privately. One connection within two minutes.")
                SelectionContainer { Text(invite.code) }
            } ?: Text("${job.percent}%")
            Button(job::cancel) { Text("Cancel") }
        }
    }
}

@Composable
private fun Receive(library:Library) {
    val context=LocalContext.current
    var code by remember { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("Received.psdaw") }
    val hosts=remember { mutableStateListOf<String>() }
    DisposableEffect(context) {
        val discovery=Discovery(context)
        val handler=Handler(Looper.getMainLooper())
        runCatching { discovery.discover { host -> handler.post { if(host !in hosts) hosts.add(host) } } }
        onDispose { discovery.close() }
    }
    val camera=rememberLauncherForActivityResult(TakePicturePreview()) { b ->
        if(b!=null) runCatching {
            val pixels=IntArray(b.width*b.height)
            b.getPixels(pixels,0,b.width,0,0,b.width,b.height)
            val image=BinaryBitmap(HybridBinarizer(RGBLuminanceSource(b.width,b.height,pixels)))
            code=Invitation.parse(QRCodeReader().decode(image).text).code
        }.onFailure { library.message="Fill the camera frame with the QR code or paste the code manually." }
    }
    val invite=remember(code) { runCatching { Invitation.parse(code) }.getOrNull() }
    val save=rememberLauncherForActivityResult(CreateDocument("application/octet-stream")) {
        if(it!=null && invite!=null) library.deliver(Delivery.PROJECT,MixOptions(),it,invite=invite)
    }
    Block {
        Label("RECEIVE ON LOCAL NETWORK")
        Text("Scan a trusted sender’s QR or paste their full code. Selecting a device fills in the address only.")
        Tool("Scan QR") { runCatching { camera.launch(null) }.onFailure { library.message="Camera unavailable. Paste the code." } }
        hosts.forEach { Tool(it) { code=it } }
        OutlinedTextField(code,{code=it.trim()},label={Text("Pairing code")})
        OutlinedTextField(name,{name=it},label={Text("Save as, including extension")})
        Button({save.launch(name)},enabled=invite!=null && name.isNotBlank()) { Text("Receive file") }
    }
}

@Composable
internal fun ExportPanel(library:Library,back:()->Unit) {
    val p=library.current
    var kind by rememberSaveable { mutableStateOf(Delivery.WAV) }
    var rate by rememberSaveable { mutableIntStateOf(48000) }
    var bits by rememberSaveable { mutableIntStateOf(24) }
    var source by rememberSaveable { mutableIntStateOf(MASTER) }
    var dry by rememberSaveable { mutableStateOf(false) }
    var normalize by rememberSaveable { mutableStateOf(false) }
    var matchLoudness by rememberSaveable { mutableStateOf(false) }
    var dither by rememberSaveable { mutableStateOf(false) }
    var start by rememberSaveable { mutableStateOf("0") }
    var end by rememberSaveable { mutableStateOf("") }
    var tail by rememberSaveable { mutableIntStateOf(2) }
    var receiving by rememberSaveable { mutableStateOf(false) }
    Tools {
        Tool("Back",click=back)
        Text("Export & transfer",style=MaterialTheme.typography.titleLarge)
        Tool(if(receiving) "Export" else "Receive") { receiving=!receiving }
    }
    if(receiving) { Receive(library); return }
    val desktop=kind==Delivery.DESKTOP
    val audio=kind!=Delivery.MIDI && kind!=Delivery.PROJECT
    val range=audio && !desktop
    val wave=desktop || kind==Delivery.WAV
    val formats=remember(rate) { Delivery.values().filter { it.supported(rate) } }
    Block {
        Label("FORMAT  /  "+kind.title)
        formats.chunked(4).forEach { row ->
            Tools { row.forEach { f -> Tool(f.title,f!=kind) { kind=f; source=MASTER; dry=false } } }
        }
        if(desktop) Text("Full mix, aligned WAV stems, MIDI, arrangement and automation.")
        else if(kind!=Delivery.PROJECT) {
            val names=p.arrangement.tracks.mapIndexed { i,t -> i to t.name }+
                listOf(RACK_BUS to "Channel Rack",MASTER to if(audio) "Master" else "All MIDI")
            var open by remember { mutableStateOf(false) }
            Box {
                Tool("Source  ·  "+names.first { it.first==source }.second+" ▾") { open=true }
                DropdownMenu(open,{open=false}) {
                    names.reversed().forEach { (id,name) ->
                        DropdownMenuItem({ Text(name) },{ source=id; open=false })
                    }
                }
            }
        }
        if(audio) {
            Tools {
                Tool("$rate Hz",kind!=Delivery.OGG) { rate=92100-rate }
                if(wave) Tool(if(bits==32) "Float 32" else "PCM $bits") { bits=if(bits==32) 16 else bits+8 }
                Tool("Tail ${tail}s") { tail=(tail+1)%6 }
            }
            if(range) {
                Text("Sixteenth steps · end excluded. Leave end blank for full length. Set tail to 0 for loops.")
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(start,{start=it.filter(Char::isDigit).take(9)},Modifier.weight(1f),label={Text("Start")})
                    OutlinedTextField(end,{end=it.filter(Char::isDigit).take(9)},Modifier.weight(1f),label={Text("End")})
                }
            }
            Tools {
                if(desktop || source!=MASTER) FilterChip(dry,{dry=!dry},{Text(if(dry) "Dry" else "Processed")})
                if(range) FilterChip(normalize,{normalize=!normalize; matchLoudness=false},{Text("Normalize")})
                if(range) FilterChip(matchLoudness,{matchLoudness=!matchLoudness; normalize=false},{Text("Match LUFS")})
                if(wave && bits!=32) FilterChip(dither,{dither=!dither},{Text("Dither")})
            }
        }
    }
    if(range && matchLoudness) {
        TargetControls(library)
        Text("Two passes measure the selected audio and tail. The ceiling takes priority. Lossy encoding can raise peaks.")
    }
    val opt=MixOptions(rate,if(wave) bits else 16,if(range) start.toIntOrNull()?:0 else 0,
        if(range) end.toIntOrNull()?:0 else 0,tail,range && normalize,wave && bits!=32 && dither,
        source,dry && (desktop || source!=MASTER),library.loudnessTarget.takeIf { range && matchLoudness })
    val save=rememberLauncherForActivityResult(remember(kind){CreateDocument(kind.mime)}) {
        if(it!=null) library.deliver(kind,opt,it)
    }
    val pick=rememberLauncherForActivityResult(OpenDocument()) {
        if(it!=null) library.deliver(kind,opt,existing=it)
    }
    Tools {
        Button({save.launch(p.name+"."+kind.ext)}) { Text("Save file") }
        Tool("Send on LAN") { library.deliver(kind,opt) }
        Tool("Send existing") { pick.launch(arrayOf("*/*")) }
    }
}
