package studio.pocket

@JvmInline
value class Tempo(val bpm: Int) {
    init { require(bpm in 20..400) }
    fun barSeconds(beats: Int = 4): Double {
        require(beats > 0)
        return beats * 60.0 / bpm
    }
}

object NativeEngine {
    init { System.loadLibrary("pocket") }
    external fun exportGraph(open:Boolean):Boolean
    external fun exportSetup(rate:Int,bpm:Int,source:Int,dry:Boolean):Boolean
    external fun exportFrame(tick:Long):Long
    external fun exportAudio(dst:FloatArray,frames:Int,rackEnd:Long)
    external fun masterMode(mode:Int)
    external fun masterRead(buffer:FloatArray?):Int
    external fun reference(index:Int)
    external fun scanModules():Array<String>
    external fun auditionVoice(voice: Int, key: Int, velocity: Int, target: ShortArray)
    external fun instrument(tick: Long, values: IntArray)
    external fun builtin(): Int
    external fun previewMode(enabled: Boolean)
    external fun preview(samples: ShortArray)
    external fun renderBlock(bpm: Int, frame: Int, buffer: ShortArray)
    external fun finishLane(id: Int)
    external fun automate(channel:Int,target:Int,points:IntArray)
    external fun ride(channel:Int,target:Int,value:Int)
    external fun strip(id: Int, word: Long, delay: Int, slots: LongArray)
    external fun meter(id: Int): Int
    external fun effects(values: LongArray)
    external fun clearSong()
    external fun rack(events: IntArray, ticks: Int, loop: Boolean)
    external fun streamWave(path:String,offset:Long,bytes:Int,channels:Int,rate:Int,reverse:Boolean,loop:Boolean):Int
    external fun wave(path: String, offset: Long, bytes: Int, channels: Int, rate: Int): Int
    external fun clip(start: Int, length: Int, offset: Int, wave: Int, steps: Int, note: Int,
        gain: Int, pan: Int, reverse: Boolean, loop: Boolean, fade: Boolean)
    external fun tone(tick: Long, duration: Int, key: Int, velocity: Int, bend: Int,
        modulation: Int, pressure: Int, gain: Int, pan: Int, fade: Boolean, voice: Int)
    external fun recordOutput(bpm: Int, lead: Long, punch: Long, length: Long, scale: Int): Int
    external fun monitor(data: ShortArray, count: Int, channels: Int, patch: Long, level: Int): Float
    external fun stretch(src: ShortArray, begin: Int, size: Int, dst: ShortArray, offset: Int, length: Int,
                         rate: Int, channels: Int, pitch: Int, mode: Int): Boolean
    external fun live(token: Int, group: Int=0, packet: IntArray?=null): Boolean
    external fun expression(bend: Int, mod: Int)
    external fun start(bpm: Int): Int
    external fun startRange(bpm: Int, start: Int, end: Int): Int
    external fun configure(beats: Int, level: Int)
    external fun pause(hold: Boolean)
    external fun songTick():Long
    external fun mappedFrame(tick:Long,tempo:Int):Long
    external fun stepsAt(frame:Long):Int
    external fun position(): Long
    external fun info(field: Int): Int
    external fun resizePlayback(frames:Int):Int
    external fun stop()
    external fun callbackCount(): Int
    external fun frameAtTick(tick: Long, bpm: Int, rate: Int): Long
}
