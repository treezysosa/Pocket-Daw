package studio.pocket

import java.io.DataInputStream
import java.io.DataOutputStream

// IDs are stable across the native bridge and project versions.
data class EffectType(val name: String, val first: String, val second: String,
                      val start: Int = 65, val tone: Int = 45, val mix: Int = 100)

val processors = listOf(
    EffectType("Compressor","Compression","Release speed"),
    EffectType("Limiter","Ceiling reduction","Release speed"),
    EffectType("Multiband compressor","Compression","High band sensitivity"),
    EffectType("Noise gate","Threshold","Closing speed",20),
    EffectType("Leveller","Target","Response"),
    EffectType("Expander","Threshold","Ratio",32),
    EffectType("De-esser","Sensitivity","Reduction"),
    EffectType("Autoduck","Depth","Recovery speed"),
    EffectType("Transient shaper","Attack bias","Damping",72),
    EffectType("Sidechain compressor","Compression","Release speed"),
    EffectType("Parametric EQ","Gain bias","Frequency"),
    EffectType("Graphic EQ","Bass","Treble",68,58),
    EffectType("Low-pass filter","Cutoff","Slope",52),
    EffectType("High-pass filter","Cutoff","Slope",38),
    EffectType("Multimode filter","Cutoff","Mode · low / band / high"),
    EffectType("Dynamic EQ","Reduction","Frequency"),
    EffectType("Reverb","Decay","Brightness",72,53,32),
    EffectType("Plate reverb","Decay","Brightness",78,84,30),
    EffectType("Room reverb","Decay","Brightness",48,42,25),
    EffectType("Tape delay","Time","Feedback",42,42,35),
    EffectType("Stereo delay","Time","Feedback",55,39,34),
    EffectType("Ping-pong delay","Time","Feedback",32,63,40),
    EffectType("Tempo delay","Beat division · ⅛ / ¼ / ½ / 1","Feedback",52,43,34),
    EffectType("Spacer","Offset","Crossfeed polarity",32,18,60),
    EffectType("Chorus","Depth","Rate",45,8),
    EffectType("Flanger","Depth","Rate",65,6),
    EffectType("Phaser","Depth","Rate",78,12),
    EffectType("Tremolo","Depth","Rate"),
    EffectType("Vibrato","Depth","Rate",10,65),
    EffectType("Rotary speaker","Depth","Rate"),
    EffectType("Distortion","Drive","Brightness",25,55,60),
    EffectType("Saturation","Drive","Bias",22,50,54),
    EffectType("Waveshaper","Fold","Level",28,45,50),
    EffectType("Bitcrusher","Bit reduction","Sample hold",82,28),
    EffectType("Tape stop","Deceleration","Length per beat",100,92),
    EffectType("Wow and flutter","Depth","Rate",20,7),
    EffectType("Stereo spreader","Width","Side gain",59,25),
    EffectType("Stereorizer","Depth","Offset",44,24),
    EffectType("Pitch shifter","Pitch · 50 is unison","Window",75),
    EffectType("Pitch correction","Strength","Speed",100,60),
    EffectType("Ember","Excitation","Crossover",42,35,60)
)

data class Insert(val id: Int, val amount: Int, val tone: Int, val wet: Int,
                  val enabled: Boolean = true, val target: Int = amount, val beats: Int = 0) {
    init {
        require(id in 1..processors.size && beats in 0..128)
        require(listOf(amount,tone,wet,target).all { it in 0..100 })
    }
    val type get() = processors[id-1]
    fun packet(): Long = listOf(id,amount,tone,wet,if (enabled) 1 else 0,target,beats)
        .foldRight(0L) { v,bits -> (bits shl 8) or v.toLong() }

    companion object {
        fun default(id: Int): Insert = with(processors[id-1]) { Insert(id,start,tone,mix) }
        fun read(word: Long): Insert {
            fun byte(i: Int) = (word ushr (8*i)).toInt() and 255
            return Insert(byte(0),byte(1),byte(2),byte(3),byte(4)==1,byte(5),byte(6))
                .also { require(it.packet()==word) }
        }
    }
}

data class Effects(val inserts: List<Insert> = emptyList(), val presets: Map<String,Insert> = emptyMap()) {
    init {
        require(inserts.size<=8 && presets.size<=128 && presets.keys.all { it.isNotBlank() && it.length<=40 })
    }
    fun publish() = NativeEngine.effects(LongArray(8) { inserts.getOrNull(it)?.packet() ?: 0L })
    fun write(out: DataOutputStream) = with(out) {
        writeByte(inserts.size)
        inserts.forEach { writeLong(it.packet()) }
        writeByte(presets.size)
        presets.forEach { (name,insert) -> writeUTF(name); writeLong(insert.packet()) }
    }
    companion object {
        fun read(input: DataInputStream) = with(input) {
            Effects(List(readUnsignedByte()) { Insert.read(readLong()) },
                List(readUnsignedByte()) { readUTF() to Insert.read(readLong()) }.toMap())
        }
    }
}
