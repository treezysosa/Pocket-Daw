package studio.pocket

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.*
import android.os.Process
import java.io.File
import java.nio.file.Files
import kotlin.math.abs

data class RecordOptions(val row: Int,val plan: TakePlan,val device: Int,val monitor: Int,
                         val tuning: Long,val scale: Int)

fun AudioManager.inputs()=getDevices(AudioManager.GET_DEVICES_INPUTS).filter {
    it.type in listOf(AudioDeviceInfo.TYPE_BUILTIN_MIC,AudioDeviceInfo.TYPE_USB_DEVICE,
        AudioDeviceInfo.TYPE_USB_HEADSET,AudioDeviceInfo.TYPE_USB_ACCESSORY,
        AudioDeviceInfo.TYPE_WIRED_HEADSET,AudioDeviceInfo.TYPE_LINE_ANALOG,AudioDeviceInfo.TYPE_LINE_DIGITAL)
}

private fun AudioManager.safeMonitor(id: Int)=getDevices(AudioManager.GET_DEVICES_OUTPUTS).any {
    it.id==id && it.type in listOf(AudioDeviceInfo.TYPE_WIRED_HEADPHONES,AudioDeviceInfo.TYPE_WIRED_HEADSET,
        AudioDeviceInfo.TYPE_USB_HEADSET,AudioDeviceInfo.TYPE_USB_DEVICE)
}

class RecordingSession(val options: RecordOptions) {
    @Volatile var stopping=false
    @Volatile var peak=0
    @Volatile var rightPeak=0
    @Volatile var highest=0
    @Volatile var hz=0f
    @Volatile var elapsed=0L
    @Volatile var status="Preparing audio"
    @Volatile var warning=""
    var folder: File?=null
    @Volatile var plan=options.plan
        private set

    fun record(context: Context,store: ProjectStore,p: Project): Project {
        plan=options.plan.forSong(p.arrangement)
        check(context.checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED) {
            "Microphone permission is required to record."
        }
        val audio=context.getSystemService(AudioManager::class.java)
        val device=audio.inputs().find { it.id==options.device }
        require(options.device==0 || device!=null) { "Input disconnected. Select an available input." }
        val capacity=64L*1024*1024-p.assets.sumOf { store.mediaFile(it).length() }
        require(p.assets.size+plan.passes<=64 && p.arrangement.tracks.sumOf { it.clips.size }+plan.passes<=2048) {
            "Not enough free media or clip slots for these takes."
        }
        val dir=Files.createTempDirectory(context.filesDir.toPath(),"record-").toFile()
        folder=dir
        File(dir,"format").writeText("${plan.channels},${plan.startBar}")
        val writer=TakeWriter(dir,plan,capacity)
        val mask=if(plan.channels==1) AudioFormat.CHANNEL_IN_MONO else AudioFormat.CHANNEL_IN_STEREO
        val minimum=AudioRecord.getMinBufferSize(48000,mask,AudioFormat.ENCODING_PCM_16BIT)
        require(minimum>0) { "48 kHz input unavailable. Try mono or another device." }
        store.prepare(p)
        val focus=AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setOnAudioFocusChangeListener { if(it<0) stopping=true }.build()
        check(!stopping && audio.requestAudioFocus(focus)==AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            "Recording interrupted before audio focus was granted."
        }
        try {
            NativeEngine.configure(p.beats,if(p.mute) 0 else p.volume)
            val recorder=AudioRecord.Builder()
                .setAudioSource(if(audio.getProperty(AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED)=="true")
                    MediaRecorder.AudioSource.UNPROCESSED else MediaRecorder.AudioSource.VOICE_RECOGNITION)
                .setAudioFormat(AudioFormat.Builder().setSampleRate(48000).setChannelMask(mask)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                .setBufferSizeInBytes(maxOf(8192*plan.channels,minimum*2)).build()
            try {
                check(recorder.state==AudioRecord.STATE_INITIALIZED && recorder.channelCount==plan.channels) {
                    "Input format unavailable. Try mono."
                }
                if(device!=null) check(recorder.setPreferredDevice(device)) { "Input selection rejected." }
                check(!stopping) { "Recording cancelled." }
                recorder.startRecording()
                check(recorder.recordingState==AudioRecord.RECORDSTATE_RECORDING) { "Cannot start microphone." }
                val pcm=ShortArray(256*plan.channels)
                // Warm up the input before starting the backing track.
                val deadline=System.nanoTime()+3000000000L
                while(!stopping) {
                    val n=recorder.read(pcm,0,pcm.size,AudioRecord.READ_NON_BLOCKING)
                    check(n>=0 && System.nanoTime()<deadline) { "No response from input." }
                    if(n>0) break
                    Thread.sleep(2)
                }
                check(!stopping) { "Recording cancelled." }
                check(NativeEngine.recordOutput(p.bpm,plan.lead,plan.punch,
                    if(plan.passes>1) plan.length else 0,options.scale)==48000) { "48 kHz output unavailable." }
                val priority=Process.getThreadPriority(Process.myTid())
                try {
                    Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
                    writer.use { read(audio,recorder,pcm,writer) }
                } finally { Process.setThreadPriority(priority) }
            } finally {
                if(recorder.recordingState==AudioRecord.RECORDSTATE_RECORDING) runCatching { recorder.stop() }
                recorder.release()
            }
        } finally {
            NativeEngine.stop()
            audio.abandonAudioFocusRequest(focus)
        }
        status="Saving takes"
        return store.addTakes(p,options.row,plan,writer.files)
    }

    private fun read(audio: AudioManager,recorder: AudioRecord,pcm: ShortArray,writer: TakeWriter) {
        var route=0
        var nextCheck=0L
        var monitoring=false
        var last=System.nanoTime()
        var frame=0L
        var anchored=false
        val startDeadline=last+3000000000L
        while(!stopping && !writer.full) {
            val n=recorder.read(pcm,0,pcm.size,AudioRecord.READ_NON_BLOCKING)
            if(n<0 || System.nanoTime()-last>2000000000L) {
                warning="Input stopped responding."
                break
            }
            if(n==0) { Thread.sleep(1); continue }
            last=System.nanoTime()
            if(frame>=nextCheck) {
                val id=recorder.routedDevice?.id ?: 0
                if(NativeEngine.info(0)<0 || (route!=0 && id!=route) ||
                    (options.device!=0 && id!=options.device)) {
                    warning="Audio route changed. Check the selected device."
                    break
                }
                route=id
                if(options.monitor>0) {
                    monitoring=audio.safeMonitor(NativeEngine.info(1))
                    warning=if(monitoring) "" else "Monitoring off. Connect wired headphones or a USB output."
                }
                nextCheck=frame+2400
            }
            val frames=n/plan.channels
            if(!anchored) {
                val position=NativeEngine.position()
                if(position<=0) {
                    check(last<startDeadline) { "Output clock did not start." }
                    continue
                }
                frame=position-frames
                anchored=true
            }
            var level=0
            var right=0
            var i=0
            while(i<n) {
                level=maxOf(level,abs(pcm[i++].toInt()))
                if(plan.channels==2 && i<n) right=maxOf(right,abs(pcm[i++].toInt()))
            }
            highest=maxOf(highest,level,right)
            rightPeak=maxOf(right,rightPeak*96/100)
            peak=maxOf(level,peak*96/100)
            if(monitoring || options.tuning != 0L) {
                hz=NativeEngine.monitor(pcm,n,plan.channels,options.tuning,if(monitoring) options.monitor else 0)
            }
            writer.append(pcm,n,frame)
            frame+=frames
            elapsed=frame
            status=when {
                frame<plan.lead -> "Count-in"
                frame<plan.first -> "Waiting for punch-in"
                else -> "Recording"
            }
        }
        if(writer.full && plan.bars==0) warning="Project media limit reached."
    }
}
