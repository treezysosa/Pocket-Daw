package studio.pocket

import java.io.DataInputStream
import java.io.DataOutputStream

data class Notebook(val title:String="",val artist:String="",val lyrics:String="",
                    val notes:String="",val rhymes:String="") {
    init {
        require(title.length<=120 && artist.length<=120)
        require(listOf(lyrics,notes,rhymes).all { it.length<=20000 })
    }
    fun write(out:DataOutputStream) {
        listOf(title,artist,lyrics,notes,rhymes).forEach(out::writeUTF)
    }
    companion object {
        fun read(input:DataInputStream)=with(input) {
            Notebook(readUTF(),readUTF(),readUTF(),readUTF(),readUTF())
        }
    }
    fun text(project:String)=listOf(title.ifBlank { project },artist,lyrics,
        "Song notes\n$notes","Rhyme notes\n$rhymes").joinToString("\n\n")
}

enum class Session(val label:String,val tempo:Int,private val kicks:List<Int> = emptyList(),private val swing:Int=0) {
    EMPTY("Empty project",120),
    HIP("Hip-hop beat",94,listOf(0,6,10),14),
    TRAP("Trap beat",142,listOf(0,3,11,14)),
    SOUL("R&B song",78,listOf(0,7,10),20),
    DRILL("Drill beat",144,listOf(0,5,10,13)),
    BOOM("Boom bap beat",88,listOf(0,3,8,10),32),
    VOCAL("Vocal recording",100),
    SAMPLE("Sample production",96),
    MIX("Mixing session",120),
    MASTERING("Mastering session",120);

    fun create():Project {
        if(this==EMPTY) return Project()
        val names=when(this) {
            VOCAL -> listOf("Backing","Lead vocal","Double","Harmony")
            SAMPLE -> listOf("Loop","Chops","Bass","Percussion")
            MIX -> listOf("Drums","Bass","Keys","Lead","Vocals","FX")
            MASTERING -> listOf("Stereo mix")
            else -> listOf("Bass","Keys","Lead","Vocals")
        }
        var layout=SongLayout(names.mapIndexed { i,n -> Track(n,i) })
        if(kicks.isNotEmpty()) {
            var beat=Pattern(swing=swing).fill(2,2)
            for(step in kicks) beat=beat.put(0,step,Strike(112))
            beat=if(this==TRAP || this==DRILL) beat.put(1,8,Strike()).put(2,14,Strike(78,repeats=3))
                else beat.fill(1,8,4)
            layout=layout.copy(rack=Rack(patterns=listOf(beat)),markers=mapOf(0 to "Verse",128 to "Chorus"))
        }
        if(this==MASTERING) layout=layout.withStrip(MASTER,Strip().mastered("Streaming"))
        return Project(label,tempo,arrangement=layout)
    }
}
