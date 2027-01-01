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
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val library by viewModels<Library>()
    private var rate by mutableIntStateOf(0)
    private var held by mutableStateOf(false)
    private val audio by lazy { getSystemService(AudioManager::class.java) }
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setOnAudioFocusChangeListener { if (it < 0) stopClick() }
        .build()

    private var bufferJob:Job?=null

    private fun managePlaybackBuffer() {
        bufferJob?.cancel()
        val mode=library.playbackMode
        library.bufferStatus=""
        if(mode==PlaybackMode.SYSTEM) return
        val policy=BufferPolicy(mode)
        bufferJob=lifecycleScope.launch {
            val burst=NativeEngine.info(4)
            val capacity=NativeEngine.info(5)
            while(rate>0) {
                val current=NativeEngine.info(0)
                val xruns=NativeEngine.info(2)
                if(current !in 1..capacity || burst<=0 || burst>capacity/2 || xruns<0) {
                    library.bufferStatus="Adaptive buffering unavailable on this output."
                    break
                }
                val requested=if(mode==PlaybackMode.ADAPTIVE) {
                    if(held) { delay(500); continue }
                    policy.request(burst,capacity,current,xruns,NativeEngine.info(6),NativeEngine.info(7))
                } else policy.request(burst,capacity,current,xruns)
                if(requested!=null) {
                    val actual=NativeEngine.resizePlayback(requested)
                    if(actual<=0 || actual==current) {
                        library.bufferStatus="Output declined a buffer change."
                        break
                    }
                    library.bufferStatus=if(actual<current) "Reduced to $actual frames."
                        else "Increased to $actual frames for stability."
                }
                delay(500)
            }
        }
    }

    private fun stopClick() {
        library.recording?.let { it.stopping=true; return }
        bufferJob?.cancel()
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
            val range=library.playRange
            if(library.performance==null && range.active) NativeEngine.startRange(bpm,range.start,range.end)
            else NativeEngine.start(bpm)
        } else 0
        if(rate>0) managePlaybackBuffer()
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
            StudioTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    LibraryHost(library) { Studio(rate, held, ::toggle, ::stopClick, library) { rate > 0 } }
                }
            }
        }
    }
}
