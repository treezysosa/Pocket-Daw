package studio.pocket

import android.os.Bundle
import android.media.AudioFocusRequest
import android.media.AudioManager
import androidx.activity.ComponentActivity
import androidx.activity.viewModels
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

class MainActivity : ComponentActivity() {
    private val library by viewModels<Library>()
    private var rate by mutableIntStateOf(0)
    private var held by mutableStateOf(false)
    private val audio by lazy { getSystemService(AudioManager::class.java) }
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setOnAudioFocusChangeListener { if (it < 0) stopClick() }
        .build()

    private fun stopClick() {
        library.recording?.let { it.stopping=true; return }
        library.performance?.stop()
        NativeEngine.stop()
        audio.abandonAudioFocusRequest(focus)
        held = false
        rate = 0
    }

    private fun toggle(bpm: Int) {
        if (rate > 0) {
            held = !held
            NativeEngine.pause(held)
            return
        }
        library.preparePlayback {
            if (lifecycle.currentState == androidx.lifecycle.Lifecycle.State.RESUMED) startOutput(bpm)
        }
    }

    private fun startOutput(bpm: Int) {
        rate = if (audio.requestAudioFocus(focus) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            NativeEngine.start(bpm)
        } else 0
        if (rate == 0) {
            audio.abandonAudioFocusRequest(focus)
            rate = -1
        }
    }

    override fun onPause() {
        library.waveEditor?.player?.close()
        library.flush()
        stopClick()
        super.onPause()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                primary = Mint, onPrimary = Color(0xFF06231B), background = Ink,
                onBackground = Color.White, surface = Panel, onSurface = Color.White
            )) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    LibraryHost(library) { Studio(rate, held, ::toggle, ::stopClick, library) { rate > 0 } }
                }
            }
        }
    }
}
