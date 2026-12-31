package studio.pocket

import kotlin.math.*

fun decibels(amplitude:Double)=20*log10(max(1e-8,amplitude))
private fun loudness(energy:Double)=if(energy>0) -.691+10*log10(energy) else -160.0

// BS.1770 pre-filter and RLB weighting. Recalculate both bilinear transforms
// for the device rate. The RLB numerator deliberately remains unscaled.
private class Weight(rate:Int, shelf:Boolean) {
    private val k=tan(PI*(if(shelf) 1681.974450955533 else 38.13547087602444)/rate)
    private val q=if(shelf) .7071752369554196 else .5003270373238773
    private val h=10.0.pow(3.999843853973347/20)
    private val b=h.pow(.4996667741545416)
    private val a=1+k/q+k*k
    private val b0=if(shelf) (h+b*k/q+k*k)/a else 1.0
    private val b1=if(shelf) 2*(k*k-h)/a else -2.0
    private val b2=if(shelf) (h-b*k/q+k*k)/a else 1.0
    private val a1=2*(k*k-1)/a
    private val a2=(1-k/q+k*k)/a
    private var z1=0.0
    private var z2=0.0
    fun run(x:Double):Double {
        val y=b0*x+z1
        z1=b1*x-a1*y+z2
        z2=b2*x-a2*y
        return y
    }
}

// Bounded 0.01 LU bins retain exact energy sums for the relative gate.
private class Distribution {
    private val counts=IntArray(10001)
    private val power=DoubleArray(counts.size)
    private var sum=0.0
    private var count=0
    fun add(e:Double) {
        val l=loudness(e)
        if(l < -70) return
        val i=((l+70)*100).roundToInt().coerceIn(counts.indices)
        counts[i]++; power[i]+=e; sum+=e; count++
    }
    fun measure(range:Boolean):Double {
        if(count==0) return if(range) 0.0 else -160.0
        val gate=((loudness(sum/count)+70-(if(range) 20 else 10))*100).roundToInt().coerceIn(counts.indices)
        var total=0.0
        var n=0
        for(i in gate..counts.lastIndex) { total+=power[i]; n+=counts[i] }
        if(!range) return loudness(total/n)
        fun percentile(p:Double):Int {
            var left=((n-1)*p).roundToInt()
            for(i in gate..counts.lastIndex) {
                left-=counts[i]
                if(left<0) return i
            }
            return counts.lastIndex
        }
        return (percentile(.95)-percentile(.1))*.01
    }
}

// Fourfold interpolation. The original samples form phase zero.
private class Interpolator {
    companion object {
        private val taps=Array(3) { p ->
            val t=DoubleArray(32) { i ->
                val x=i-15-(p+1)*.25
                sin(PI*x)/(PI*x)*(.42+.5*cos(PI*x/16)+.08*cos(PI*x/8))
            }
            val norm=t.sum()
            DoubleArray(32) { t[it]/norm }
        }
    }
    private val data=DoubleArray(64)
    private var pos=0
    fun peak(x:Double):Double {
        pos=(pos-1) and 31
        data[pos]=x; data[pos+32]=x
        var peak=abs(x)
        for(t in taps) {
            var v=0.0
            for(i in 0..31) v+=data[pos+i]*t[i]
            peak=max(peak,abs(v))
        }
        return peak
    }
}

data class Reading(val momentary:Double,val shortTerm:Double,val integrated:Double,val range:Double,
    val peak:Double,val maximum:Double,val correlation:Double,val balance:Double,
    val hz:Double,val bins:DoubleArray,val left:FloatArray,val right:FloatArray)

class Analyzer(val rate:Int) {
    init { require(rate in 8000..384000) }
    private val shelf=Array(2) { Weight(rate,true) }
    private val high=Array(2) { Weight(rate,false) }
    private val interpolators=Array(2) { Interpolator() }
    private val energy=DoubleArray(30)
    private val integrated=Distribution()
    private val range=Distribution()
    private val history=Array(2) { FloatArray(8192) }
    private var cursor=0
    private var frames=0
    private var blocks=0
    private var sum=0.0
    private var m=0.0
    private var s=0.0
    private var peak=0.0
    private var maximum=0.0

    fun feed(data:FloatArray,count:Int=data.size) {
        require(count in 0..data.size && count%2==0)
        var i=0
        while(i<count) {
            for(c in 0..1) {
                val sample=data[i++]
                history[c][cursor]=sample
                val x=sample.toDouble()
                val y=high[c].run(shelf[c].run(x))
                sum+=y*y
                peak=max(peak,interpolators[c].peak(x))
            }
            cursor=(cursor+1) and 8191
            if(++frames>=rate/10) {
                energy[blocks%30]=sum/frames
                blocks++; frames=0; sum=0.0
                if(blocks>=4) {
                    m=0.0
                    for(j in 1..4) m+=energy[(blocks-j)%30]*.25
                    integrated.add(m)
                }
                if(blocks>=30) {
                    s=energy.sum()/30
                    if(blocks%10==0) range.add(s)
                }
            }
        }
        maximum=max(maximum,peak)
    }

    // Flush only the true-peak filter delay, without adding silence to LUFS windows.
    fun finishGain(target: LoudnessTarget): Double {
        repeat(32) {
            for (filter in interpolators) maximum=max(maximum,filter.peak(0.0))
        }
        return 10.0.pow(target.gainDb(integrated.measure(false),decibels(maximum))/20)
    }

    fun read(n:Int=4096,channel:Int=0):Reading {
        require(n in listOf(1024,2048,4096,8192) && channel in 0..2)
        fun trace(c:Int)=FloatArray(n) { history[c][(cursor-n+it) and 8191] }
        val left=trace(0); val right=trace(1)
        var ll=0.0; var rr=0.0; var lr=0.0
        val real=DoubleArray(n)
        val imag=DoubleArray(n)
        for(i in 0 until n) {
            val a=left[i].toDouble(); val b=right[i].toDouble()
            ll+=a*a; rr+=b*b; lr+=a*b
            val v=when(channel) { 1->a; 2->b; else->(a+b)*.5 }
            real[i]=v*(.5-.5*cos(2*PI*i/n))
        }
        // In-place radix-2 FFT with Hann amplitude compensation.
        val bits=Integer.numberOfTrailingZeros(n)
        for(i in 0 until n) {
            val j=Integer.reverse(i) ushr (32-bits)
            if(j>i) { val x=real[i]; real[i]=real[j]; real[j]=x }
        }
        var w=2
        while(w<=n) {
            for(j in 0 until w/2) {
                val a=cos(2*PI*j/w); val b= -sin(2*PI*j/w)
                for(i in j until n step w) {
                    val k=i+w/2
                    val x=a*real[k]-b*imag[k]; val y=b*real[k]+a*imag[k]
                    real[k]=real[i]-x; imag[k]=imag[i]-y
                    real[i]+=x; imag[i]+=y
                }
            }
            w*=2
        }
        val bins=DoubleArray(n/2) { decibels(4*hypot(real[it],imag[it])/n) }
        val k=(max(1,round(40.0*n/rate).toInt())..min(n/2-2,round(1600.0*n/rate).toInt())).maxByOrNull { bins[it] } ?: 1
        val d=bins[k-1]-2*bins[k]+bins[k+1]
        val hz=if(bins[k]< -65 || d>=0) 0.0 else (k+(.5*(bins[k-1]-bins[k+1])/d).coerceIn(-.5,.5))*rate/n
        val r=Reading(loudness(m),loudness(s),integrated.measure(false),range.measure(true),
            decibels(peak),decibels(maximum),(lr/max(1e-18,sqrt(ll*rr))).coerceIn(-1.0,1.0),
            (sqrt(rr)-sqrt(ll))/max(1e-12,sqrt(rr)+sqrt(ll)),hz,bins,left,right)
        peak=0.0
        return r
    }
}

val masteringPresets=linkedMapOf(
    "Hip-hop" to listOf(56,51,34,25,16,38), "Trap" to listOf(58,54,39,21,21,42),
    "R&B" to listOf(53,52,27,18,12,32), "Pop" to listOf(51,56,35,20,19,40),
    "EDM" to listOf(55,55,43,25,24,45), "Soul" to listOf(52,48,24,26,9,30),
    "Lo-fi" to listOf(54,42,26,37,6,26), "Streaming" to listOf(50,50,20,10,8,32),
    "Instrumental" to listOf(51,53,23,16,25,31), "Vocals" to listOf(47,54,29,12,10,36)
)
fun Strip.mastered(name:String):Strip {
    val v=masteringPresets.getValue(name)
    val chain=listOf(Insert(12,v[0],v[1],55),Insert(1,v[2],46,45),Insert(3,v[2],55,30),
        Insert(32,v[3],50,18),Insert(37,55,30,v[4]),Insert(2,v[5],52,100))
    return copy(effects=effects.copy(inserts=chain))
}

data class LoudnessTarget(val lufs: Int = -14, val ceiling: Int = -1) {
    init {
        require(lufs in -30..-8 && ceiling in -6..-1)
    }

    // Apply one constant gain. Preserve dynamics and avoid raising gated silence.
    fun gainDb(integrated: Double, maximum: Double): Double {
        require(integrated.isFinite() && maximum.isFinite())
        val requested = if (integrated < -70) 0.0 else lufs - integrated
        return minOf(requested, ceiling - maximum, 24.0)
    }
}
