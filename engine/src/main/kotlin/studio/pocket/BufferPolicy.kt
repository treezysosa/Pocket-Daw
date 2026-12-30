package studio.pocket

enum class PlaybackMode(val title:String) {
    SYSTEM("Device default"), LIVE("Responsive"), STABLE("Stable")
}

// Called on the control thread. Never shrink an active stream in response to a dropout.
class BufferPolicy(private val mode:PlaybackMode) {
    private var last=-1

    fun request(burst:Int,capacity:Int,current:Int,xruns:Int):Int? {
        if(mode==PlaybackMode.SYSTEM || burst<=0 || capacity<=0 ||
            current !in 1..capacity || xruns<0 || burst>capacity/2) return null
        val first=last<0
        val dropout=xruns>last
        last=xruns
        val desired=when {
            first && mode==PlaybackMode.LIVE -> 2L*burst
            first -> maxOf(current.toLong(),4L*burst)
            dropout -> current.toLong()+burst
            else -> return null
        }
        return desired.coerceAtMost(capacity.toLong()).toInt().takeUnless { it==current }
    }
}
