package studio.pocket

import android.os.Bundle
import android.media.AudioFocusRequest
import android.media.AudioManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    private var rate by mutableIntStateOf(0)
    private val audio by lazy { getSystemService(AudioManager::class.java) }
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setOnAudioFocusChangeListener { if (it < 0) stopClick() }
        .build()

    private fun stopClick() {
        NativeEngine.stop()
        audio.abandonAudioFocusRequest(focus)
        rate = 0
    }

    private fun toggle(bpm: Int) {
        if (rate > 0) return stopClick()
        rate = if (audio.requestAudioFocus(focus) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            NativeEngine.start(bpm)
        } else 0
        if (rate == 0) {
            audio.abandonAudioFocusRequest(focus)
            rate = -1
        }
    }

    override fun onPause() {
        stopClick()
        super.onPause()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                primary = Color(0xFF70F3C3), background = Color(0xFF101319)
            )) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    TimingPanel(rate, ::toggle)
                }
            }
        }
    }
}

@Composable
private fun TimingPanel(rate: Int, toggle: (Int) -> Unit) {
    val sampleRate = if (rate > 0) rate else 48000
    var bpm by rememberSaveable { mutableIntStateOf(120) }
    val frames = NativeEngine.frameAtTick(3840, bpm, sampleRate)
    Column(
        Modifier.safeDrawingPadding().wrapContentSize(Alignment.Center)
            .widthIn(max = 520.dp).verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineLarge)
        Text(stringResource(R.string.tagline))
        Spacer(Modifier.height(16.dp))
        Card {
            Column(Modifier.padding(20.dp)) {
                Text("BAR LENGTH    /    4⁄4", color = MaterialTheme.colorScheme.primary)
                Text("$bpm BPM", style = MaterialTheme.typography.displaySmall)
                Slider(bpm.toFloat(), { bpm = kotlin.math.round(it).toInt() }, enabled = rate <= 0, valueRange = 20f..400f)
                Text("%.3f seconds".format(Tempo(bpm).barSeconds()))
                Text("$frames frames at $sampleRate Hz")
                Button(onClick = { toggle(bpm) }, modifier = Modifier.fillMaxWidth()) {
                    Text(if (rate > 0) "Stop" else "Start metronome")
                }
                if (rate < 0) Text("Audio unavailable. Check your output and try again.")
            }
        }
    }
}
