package studio.pocket

data class ClipRef(val row:Int, val index:Int)
enum class GroupEdit { MOVE, DUPLICATE, MUTE, DELETE }

fun SongLayout.editClips(refs:Set<ClipRef>, edit:GroupEdit, delta:Int=0):SongLayout? {
    if(refs.isEmpty()) return null
    val clips=refs.map { tracks.getOrNull(it.row)?.clips?.getOrNull(it.index) ?: return null }
    val duplicate=edit==GroupEdit.DUPLICATE
    if(duplicate && tracks.sumOf { it.clips.size }+clips.size>2048) return null
    val offset=when(edit) {
        GroupEdit.DUPLICATE -> clips.maxOf { it.end }-clips.minOf { it.start }
        GroupEdit.MOVE -> delta
        else -> 0
    }
    if(clips.any { it.start.toLong()+offset<0 || it.end.toLong()+offset>END }) return null
    val mute=clips.any { !it.muted }
    val groups=refs.groupBy { it.row }
    return copy(tracks=tracks.mapIndexed { row,t ->
        val indices=groups[row]?.map { it.index }?.toSet() ?: return@mapIndexed t
        val edited=when(edit) {
            GroupEdit.DUPLICATE -> t.clips+indices.sorted().map { i ->
                val c=t.clips[i]
                c.copy(start=c.start+offset,takeGroup=0)
            }
            GroupEdit.DELETE -> t.clips.filterIndexed { i,_ -> i !in indices }
            else -> t.clips.mapIndexed { i,c ->
                if(i !in indices) c else if(edit==GroupEdit.MUTE) c.copy(muted=mute)
                else c.copy(start=c.start+offset)
            }
        }
        t.copy(clips=edited,frozen="")
    })
}

fun Clip.resizeBy(delta:Int):Clip = copy(length=(length+delta).coerceIn(1,END-start))

// Return the peak over a visible column in source time, including a loop crossing.
fun SampleMap.clipPeak(clip:Clip, from:Double, to:Double, bpm:Int):Float {
    val scale=15.0/(bpm*seconds)
    val start=(clip.offset+from)*scale
    val length=(to-from)*scale
    if(!clip.loop && start>=1.0) return 0f
    val first=if(clip.loop) start%1.0 else start
    val last=(first+length).coerceAtMost(if(clip.loop) first+1 else 1.0)
    var peak=0f
    for(i in (first*peaks.size).toInt() until kotlin.math.ceil(last*peaks.size).toInt()) {
        val bin=i%peaks.size
        peak=maxOf(peak,peaks[if(clip.reverse) peaks.lastIndex-bin else bin])
    }
    return peak
}
