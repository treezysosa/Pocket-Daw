package studio.pocket

import android.os.Bundle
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
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                primary = Color(0xFF70F3C3), background = Color(0xFF101319)
            )) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    TimingPanel()
                }
            }
        }
    }
}

@Composable
private fun TimingPanel() {
    var bpm by rememberSaveable { mutableIntStateOf(120) }
    val frames = NativeEngine.frameAtTick(3840, bpm, 48000)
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
                Slider(bpm.toFloat(), { bpm = kotlin.math.round(it).toInt() }, valueRange = 20f..400f)
                Text("%.3f seconds".format(Tempo(bpm).barSeconds()))
                Text("$frames frames at 48 kHz")
            }
        }
    }
}
