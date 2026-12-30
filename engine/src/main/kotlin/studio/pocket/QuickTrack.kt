package studio.pocket

import java.io.InputStream

// Quick additions are independent lanes. Never overwrite the user's current selection.
fun SongLayout.appendLane(title:String,clip:Clip?=null):SongLayout {
    require(tracks.size<64) { "This project already has 64 tracks." }
    require(clip==null || tracks.sumOf { it.clips.size }<2048) { "This project already has 2,048 clips." }
    val name=title.trim().take(40).ifEmpty { "Track ${tracks.size+1}" }
    return copy(tracks=tracks+Track(name,tracks.size%8,listOfNotNull(clip)))
}

fun SongLayout.appendMidi(notes:List<Note>):SongLayout {
    require(notes.isNotEmpty() && notes.size<=NOTE_LIMIT) { "Choose a MIDI file with 1 to $NOTE_LIMIT notes." }
    val length=(notes.maxOf { it.end }.toLong()+STEP-1)/STEP
    require(length in 1..END.toLong()) { "MIDI exceeds the timeline limit." }
    return appendLane("MIDI ${tracks.size+1}",Clip(0,length.toInt(),steps=0,notes=notes))
}

fun ProjectStore.appendWave(p:Project,name:String,input:InputStream):Project {
    var layout=p.arrangement
    val next=attach(p,name,input) { file,asset ->
        val length=Wave.inspect(file).steps(p.bpm)
        layout=layout.appendLane(name.substringBeforeLast('.'),Clip(0,length,asset.hash))
    }
    return next.copy(arrangement=layout)
}
