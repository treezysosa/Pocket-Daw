package studio.pocket

import java.io.*

data class ModuleSpec(val key:String,val voice:Boolean,val slot:Int,val title:String,val category:String,
                      val major:Int=1,val minor:Int=0)

val moduleCatalog=listOf(
    ModuleSpec("studio.pocket.lumen",true,Instrument.LUMEN.ordinal,"Lumen","Phase modulation"),
    ModuleSpec("studio.pocket.ember",false,41,"Ember","Harmonic exciter")
)

fun verifyModules(records:Array<String>):List<ModuleSpec> {
    require(records.size==moduleCatalog.size) { "Unexpected module count" }
    val result=records.map { record ->
        val f=record.split('|')
        require(f.size==9 && f[5]=="1" && f[8]=="ok") { "Module failed compatibility or audio checks" }
        moduleCatalog.singleOrNull { m ->
            m.key==f[0] && m.title==f[1] && m.category==f[2] &&
                f[3]==(if(m.voice) "voice" else "insert") && m.slot.toString()==f[4] &&
                m.major.toString()==f[6] && m.minor.toString()==f[7]
        } ?: error("Unknown module or version")
    }
    require(result.distinct().size==result.size) { "Duplicate module" }
    return result
}

// Data only. A preset must be bound to the selected, verified module before application.
data class ModulePreset(val spec:ModuleSpec,val patch:Patch?=null,val insert:Insert?=null) {
    init {
        require(spec in moduleCatalog)
        if(spec.voice) require(patch!=null && patch.kind.ordinal==spec.slot && patch.zones.isEmpty() && insert==null)
        else require(patch==null && insert?.id==spec.slot)
    }
    fun apply(song:SongLayout,row:Int):SongLayout {
        val t=song.tracks[row]
        if(patch!=null) return song.replace(row,t.copy(patch=patch,frozen=""))
        val strip=song.strip(row)
        val fx=strip.effects
        require(fx.inserts.size<8) { "This channel already has eight inserts" }
        return song.withStrip(row,strip.copy(effects=fx.copy(inserts=fx.inserts+requireNotNull(insert))))
    }
    fun encode():ByteArray=ByteArrayOutputStream().also { bytes ->
        DataOutputStream(bytes).use { out ->
            out.writeInt(0x50535031)
            out.writeUTF(spec.key)
            out.writeShort(spec.major)
            out.writeShort(spec.minor)
            if(patch!=null) patch.write(out) else out.writeLong(requireNotNull(insert).packet())
        }
    }.toByteArray()
    companion object {
        fun decode(source:InputStream,spec:ModuleSpec):ModulePreset {
            val bytes=ByteArray(1025)
            var size=0
            while(size<bytes.size) {
                val n=source.read(bytes,size,bytes.size-size)
                if(n<0) break
                require(n>0)
                size+=n
            }
            require(size in 1..1024) { "Preset must be 1–1024 bytes" }
            return DataInputStream(ByteArrayInputStream(bytes,0,size)).use { input ->
                require(input.readInt()==0x50535031 && input.readUTF()==spec.key &&
                    input.readUnsignedShort()==spec.major && input.readUnsignedShort()==spec.minor) {
                    "Wrong module or unsupported preset version"
                }
                val preset=if(spec.voice) ModulePreset(spec,patch=Patch.read(input))
                    else ModulePreset(spec,insert=Insert.read(input.readLong()))
                require(input.read()==-1 && preset.encode().contentEquals(bytes.copyOf(size))) { "Invalid preset data" }
                preset
            }
        }
    }
}
