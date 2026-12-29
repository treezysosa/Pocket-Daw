package studio.pocket

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack

// A bounded preview outside the transport, released on replacement or screen exit.
internal class Audition {
    private var output: AudioTrack? = null

    fun close() {
        output?.release()
        output = null
    }

    fun play(n: Note) {
        close()
        if (n.muted) return
        val samples = if (n.voice == 0) audition(n) else ShortArray(9600).also {
            NativeEngine.auditionVoice(n.voice, n.key, n.velocity, it)
        }
        play(samples, false)
    }

    fun play(samples: ShortArray, stereo: Boolean) {
        close()
        val audio = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(48000)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setChannelMask(if (stereo) AudioFormat.CHANNEL_OUT_STEREO else AudioFormat.CHANNEL_OUT_MONO).build())
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(samples.size * 2)
            .build()
        output = audio
        check(audio.write(samples, 0, samples.size) == samples.size)
        audio.play()
    }
}
