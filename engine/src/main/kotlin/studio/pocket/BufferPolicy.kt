package studio.pocket

enum class PlaybackMode(val title:String) {
    SYSTEM("Device default"), LIVE("Responsive"), STABLE("Stable"), ADAPTIVE("Adaptive")
}

// Called on the control thread. Never shrink an active stream in response to a dropout.
class BufferPolicy(private val mode:PlaybackMode) {
    private var last=-1

    private var lastMissed=-1
    private var quiet=0
    private var protect=false
    private var overloaded=0

    fun request(burst:Int,capacity:Int,current:Int,xruns:Int,
                loadPermille:Int=-1,missed:Int=-1):Int? {
        if(mode==PlaybackMode.SYSTEM || burst<=0 || capacity<=0 ||
            current !in 1..capacity || xruns<0 || burst>capacity/2) return null
        val first=last<0
        val dropout=!first && xruns>last
        last=xruns
        if(mode==PlaybackMode.ADAPTIVE) {
            if(loadPermille<0 || missed<0) return null
            val late=lastMissed>=0 && missed>lastMissed
            lastMissed=missed
            // Polling interval is 500 ms. A single late callback resets the quiet period.
            quiet=if(first || late || dropout || loadPermille>=500) 0 else quiet+1
            overloaded=if(late && loadPermille>=750) overloaded+1 else 0
            if(dropout || overloaded>=2) {
                protect=true
                overloaded=0
                return minOf(capacity.toLong(),current.toLong()+burst).toInt().takeIf { it>current }
            }
            val floor=2*burst
            if(current<floor) return floor
            if(!protect && quiet>=20 && current>floor) {
                quiet=0
                return maxOf(floor,current-burst)
            }
            return null
        }
        val desired=when {
            first && mode==PlaybackMode.LIVE -> 2L*burst
            first -> maxOf(current.toLong(),4L*burst)
            dropout -> current.toLong()+burst
            else -> return null
        }
        return desired.coerceAtMost(capacity.toLong()).toInt().takeUnless { it==current }
    }
}
