"""Generate the original Pocket one-shots. Run from the repository root with NumPy."""
from pathlib import Path
import wave
import hashlib
import numpy as np

out = Path("app/src/main/assets/drums")
out.mkdir(parents=True, exist_ok=True)
rate = 24000
groups = ["Cymbal", "Open hat", "Closed hat", "Kick", "808", "Snare", "Clap",
          "Tom", "Percussion", "Rimshot", "Shaker", "Crash", "Riser", "Impact", "SFX"]
seen = set()
for i in range(250):
    group = groups[i % len(groups)]
    v = i // len(groups)
    rng = np.random.default_rng(5321+i)
    length = [1.1,.55,.14,.49,1.4,.38,.32,.53,.31,.18,.21,1.65,1.9,1.1,.68][i%15]
    t = np.arange(int(rate*length*(.7 + .07*(v%5)+.12*(v//5))))/rate
    x = t/t[-1]
    noise = rng.standard_normal(len(t))
    fizz = np.diff(noise, prepend=0)
    def tone(freq):
        return np.sin(2*np.pi*np.cumsum(np.broadcast_to(freq,t.shape))/rate)
    def decay(n):
        return np.exp(-n*x)
    if group in ("Kick","808","Tom"):
        base = {"Kick":42,"808":33,"Tom":85}[group]*2**(v/15)
        sig = tone(base*(1+(2+v%4)*np.exp(-t*(31+v*4))))
        sig = np.tanh(sig*(1+v%6*.5))*decay(3 if group=="808" else 5)+noise*.26*np.exp(-220*t)
    elif group in ("Snare","Clap","Rimshot"):
        sig = (.32*noise+.1*fizz)*decay(6)
        if group == "Clap":
            for j in range(4):
                y = t-j*(.007+v*.00048)
                sig += noise*(y>=0)*np.exp(-180*y)*.46
        else:
            f = (145+v*8)*(3 if group=="Rimshot" else 1)
            sig += (.8*tone(f)+.38*tone(1.64*f))*decay(10)
    elif group in ("Cymbal","Open hat","Closed hat","Crash","Shaker"):
        metal = sum(tone((3100+v*153)*ratio) for ratio in (1,1.19,1.42,1.78))
        sig = (fizz*.42 + metal*(.035+.04*(v%5)))*decay(4+v%4)
        if group=="Shaker":
            sig *= x*np.exp(-4*x)
        if group=="Crash":
            sig += .26*noise*decay(3)
    elif group=="Riser":
        sig = (tone((120+v*31)*2**(x*3))+.4*fizz)*x**(1+v%4)
    elif group=="Impact":
        sig = tone(34+v*2+170*decay(25))*decay(4)+np.convolve(noise,np.ones(9),"same")*.25*decay(6)
    elif group=="Percussion":
        sig = (tone(215+v*28+110*decay(15))+.42*tone(536+v*53))*decay(7)
    else:
        sig = tone(650+v*44+(120+12*v)*tone(4+v))*decay(4)
    sig *= np.minimum(1,t*2000)*np.minimum(1,(t[-1]-t)*75)
    # Control peak and limit the RMS difference between noisy and tonal hits.
    pcm = (sig*min(27200/np.max(abs(sig)),5400/np.sqrt(np.mean(sig**2)))).astype("<i2")
    assert np.max(abs(pcm))>3000
    seen.add(hashlib.sha256(pcm).digest())
    with wave.open(str(out/f"{i}.wav"),"wb") as f:
        f.setparams((1,2,rate,0,"NONE","NONE"))
        f.writeframes(pcm.tobytes())
assert len(seen)==250
