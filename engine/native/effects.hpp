#pragma once
#include "sdk/modules.hpp"
#include <algorithm>
#include <array>
#include <cmath>
#include <cstdint>
#include <vector>

namespace pocket::fx {
constexpr float tau = 6.28318530718f;
struct Controls {
    int id, amount, tone, wet, enabled, target, beats;
    explicit Controls(uint64_t word) : id(word&255), amount(word>>8&255), tone(word>>16&255),
        wet(word>>24&255), enabled(word>>32&1), target(word>>40&255), beats(word>>48&255) {}
};

inline float follow(float& state, float value, float speed) {
    state += speed*(value-state);
    return state;
}

struct Channel {
    float low=0, high=0, fast=0, slow=0, band=0, bottom=0, feedback=0;
    std::array<float,4> allpass{};
    float filter(float x, float frequency, float damping, float rate) {
        const float g=std::tan(.5f*tau*std::min(.42f,frequency/rate));
        const float b=(band+g*(x-bottom))/(1+g*(g+damping));
        const float l=bottom+g*b;
        band=2*b-band;
        bottom=2*l-bottom;
        return b;
    }
};

class Processor {
    float rate=48000, bpm=120, a=0, b=0, mix=0, phase=0, head=0, envelope=0;
    float window=.05f, lastFraction=0, fundamental=0;
    sdk::State extensionState{};
    int scaleMask=4095;
    float crossing=0, filtered=0, correction=1, desired=1;
    int id=0, pos=0, valid=0, period=0;
    std::array<Channel,2> channels{};
    std::vector<std::array<float,2>> ring;
    float tap(int ch,float seconds) const {
        float delay=std::clamp(seconds*rate,1.f,float(ring.size()-2));
        int n=int(delay);
        if (n>valid) return 0;
        int i=pos-n;
        if (i<0) i+=int(ring.size());
        float x=ring[i][ch], y=n==valid?0:ring[i?i-1:ring.size()-1][ch];
        return x+(delay-n)*(y-x);
    }
    // Downward compression with a variable threshold and release.
    float compress(float peak) const {
        float threshold=.82f-.8f*a;
        return peak>threshold ? std::pow(threshold/peak,.75f) : 1.f;
    }
    float dynamics(Channel& c,float x,float key,float pulse) {
        float v=std::abs(x);
        float fast=follow(c.fast,v,v>c.fast?std::min(1.f,1800/rate):80/rate);
        float slow=follow(c.slow,v,v>c.slow?120/rate:8/rate);
        float low=follow(c.low,x,1-std::exp(-tau*230/rate));
        float high=x-follow(c.high,x,1-std::exp(-tau*3500/rate));
        float mid=x-high-low;
        float threshold=.005f+.36f*a;
        switch(id) {
            case 1: return x*compress(envelope);
            case 2: return x*std::min(1.f,(1-.93f*a)/std::max(.001f,envelope));
            case 3: {
                float sum=0;
                const float bands[]={low,mid,high};
                for(int i=0;i<3;++i) {
                    float& e=c.allpass[i];
                    float p=std::abs(bands[i])*(1.5f+i*b);
                    sum+=bands[i]*compress(follow(e,p,p>e?1200/rate:15/rate));
                }
                return sum;
            }
            case 4: return x*follow(c.feedback,fast>threshold?1.f:0.f,fast>threshold?900/rate:(5+90*b)/rate);
            case 5: return x*std::clamp((.05f+a*.35f)/(.02f+envelope),.2f,4.f);
            case 6: return x*std::pow(std::min(1.f,envelope/threshold),1+3*b);
            case 7: return x-high*std::min(1.f,follow(c.feedback,std::abs(high),300/rate)*(1+50*a))*(.3f+.7f*b);
            case 8: return x*(1-a*std::exp(-pulse*(2+14*b)));
            case 9: return x*(1+(a*4-2)*std::clamp((fast-slow)/(.01f+slow*b),-1.f,1.f));
            case 10: return x*compress(key);
            case 11: return x+(4*a-2)*c.filter(x,70*std::exp2(7*b),.85f,rate);
            case 12: return low*2*a+mid+high*2*b;
            case 13: case 14: {
                float cutoff=35*std::exp2(9*a);
                float lp=follow(c.feedback,x,1-std::exp(-tau*cutoff/rate));
                float result=id==13?lp:x-lp;
                float lp2=follow(c.band,result,1-std::exp(-tau*cutoff/rate));
                return result+b*((id==13?lp2:result-lp2)-result);
            }
            case 15: {
                float bp=c.filter(x,50*std::exp2(8*a),.7f,rate);
                return b<.33f?c.bottom:b<.67f?bp:x-c.bottom-.7f*bp;
            }
            case 16: return x-c.filter(x,90*std::exp2(7*b),1,rate)*std::min(1.f,envelope*a*5);
        }
        return x;
    }
    // Estimate a monophonic period from filtered rising crossings. Reject out-of-range periods.
    void detect(float mono) {
        float last=filtered;
        follow(filtered,mono,1-std::exp(-tau*900/rate));
        period=std::min(period+1,int(rate));
        if(filtered<-.007f) crossing=1;
        if(crossing && filtered>=0 && last<0) {
            if(period>rate/1050 && period<rate/65) {
                float fraction=filtered/(filtered-last);
                float hz=rate/(period+lastFraction-fraction);
                lastFraction=fraction;
                fundamental=hz;
                float midi=69+12*std::log2(hz/440.f);
                float target=std::round(midi);
                float distance=13;
                for(int key=int(midi)-12;key<=int(midi)+12;++key) {
                    if((scaleMask & (1<<(key%12))) && std::abs(key-midi)<distance) {
                        target=float(key);
                        distance=std::abs(key-midi);
                    }
                }
                desired=std::exp2((target-midi)*a/12);
            }
            crossing=0; period=0;
        }
        if(period>rate/60) { desired=1; fundamental=0; }
        follow(correction,desired,(5+145*b)/rate);
    }
    float shifted(int ch,float window) const {
        float second=head<.5f?head+.5f:head-.5f;
        float weight=.5f-.5f*std::cos(tau*head);
        return weight*tap(ch,.002f+head*window)+(1-weight)*tap(ch,.002f+second*window);
    }
    float creative(int ch,float x,float other,float pulse) {
        Channel& c=channels[ch];
        const float wave=std::sin(tau*(phase+.25f*ch));
        float write=x, y=x;
        switch(id) {
            case 17: case 18: case 19: {
                // Diffuse four non-coincident reflections into a damped stereo feedback loop.
                float size=(id==17?.079f:id==18?.041f:.021f)*(1+.07f*ch);
                float tail=.36f*tap(ch,size)+.27f*tap(1-ch,size*.79f)
                    -.21f*tap(ch,size*.61f)+.16f*tap(1-ch,size*.43f);
                if(id==18) {
                    // Dense plate reflections with slight dispersion.
                    tail=.7f*tail+.15f*tap(ch,.011f+.0001f*wave)-.13f*tap(1-ch,.0157f);
                }
                float diffuse=follow(c.feedback,tail,.08f+.9f*b);
                for(auto& state:c.allpass) {
                    float v=state-.55f*diffuse;
                    state=diffuse+.55f*v; diffuse=v;
                }
                write=x+diffuse*(.25f+.72f*a);
                y=diffuse*1.6f;
                if(id==19) y+=.34f*tap(ch,.0051f+.001f*ch)+.22f*tap(1-ch,.0127f);
                break;
            }
            case 20: case 21: case 22: case 23: {
                float time=.035f+.69f*a;
                if(id==20) time+=wave*.0006f;
                if(id==21) time*=ch?.75f:1;
                if(id==23) time=std::min(.99f,60/bpm*(a<.25f?.125f:a<.5f?.25f:a<.75f?.5f:1.f));
                y=tap(ch,time);
                float echo=id==22?tap(1-ch,time):y;
                if(id==22) write=ch?0:.5f*(x+other);
                write+=echo*b*.88f;
                if(id==20) write=std::tanh(follow(c.feedback,write,.48f)*1.3f);
                break;
            }
            case 24: y=.65f*x+.65f*tap(1-ch,.003f+.048f*a)*(1-2*b); break;
            case 25: y=.5f*(x+tap(ch,.018f+wave*.009f*a)); break;
            case 26: {
                float delay=tap(ch,.001f+.004f*a*(1+wave));
                write=x+.57f*delay;
                y=.6f*(x+delay); break;
            }
            case 27: {
                float k=.15f+.8f*a*(.5f+.5f*wave);
                for(auto& state:c.allpass) {
                    float v=state-k*y;
                    state=y+k*v; y=v;
                }
                y=.5f*(x+y); break;
            }
            case 28: y=x*(1-a*.5f*(1+wave)); break;
            case 29: y=tap(ch,.007f+.006f*a*wave); break;
            case 30: {
                float spin=std::sin(tau*phase)*(ch?1:-1);
                y=tap(ch,.003f+.0014f*spin*a)*(1+.55f*spin*a); break;
            }
            case 31: y=follow(c.low,std::clamp(x*(1+35*a),-1.f,1.f),.04f+.96f*b); break;
            case 32: y=std::tanh(x*(1+9*a)+b-.5f)-std::tanh(b-.5f); break;
            case 33: y=std::sin(x*(1+12*a))*(.25f+.75f*b); break;
            case 34: {
                int levels=1<<int(15-13*a);
                if(pos%(1+int(31*b))==0) c.feedback=std::round(x*levels)/levels;
                y=c.feedback; break;
            }
            case 35: {
                float t=std::min(1.f,pulse/(.1f+.9f*b));
                float lag=.5f*a*t*t*(.1f+.9f*b)*60/bpm;
                y=tap(ch,lag)*std::min(1.f,20*(1-t)); break;
            }
            case 36: y=tap(ch,.01f+a*(.004f*wave+.00028f*std::sin(11*tau*phase))); break;
            case 37: y=.5f*(x+other)+a*(x-other)*(1+b); break;
            case 38: y=x+(ch?1:-1)*a*.5f*(tap(0,.003f+.025f*b)+tap(1,.003f+.025f*b)); break;
            case 39:
            case 40: y=shifted(ch,window); break;
        }
        ring[pos][ch]=write;
        return y;
    }
public:
    float detectedHz() const { return period>rate/60 ? 0.f : fundamental; }
    void scale(int mask) { scaleMask=mask&4095; }
    void prepare(int hz,int tempo,bool history=true) {
        rate=float(hz); bpm=float(tempo); id=0;
        if(history) ring.resize(hz+4); else decltype(ring){}.swap(ring);
    }
    void process(float* out,const float* side,int frames,int64_t start,Controls p) noexcept {
        const auto* extension=p.id>40?sdk::find(sdk::Kind::Insert,p.id):nullptr;
        if(p.id<1 || (p.id>40 && !extension) || (!extension && p.id>=17 && ring.empty())) { id=0; return; }
        if(id!=p.id) {
            extensionState={};
            window=.05f; id=p.id; a=p.amount*.01f; b=p.tone*.01f; mix=p.enabled?p.wet*.01f:0;
            channels={}; pos=valid=period=0;
            fundamental=lastFraction=envelope=head=phase=filtered=crossing=0; correction=desired=1;
        }
        const float speed=std::min(1.f,200/rate);
        for(int i=0;i<frames;++i) {
            double beat=(start+i)*double(bpm)/(60*rate);
            float ramp=p.beats?float(std::min(1.,beat/p.beats)):0;
            follow(a,(p.amount+(p.target-p.amount)*ramp)*.01f,speed);
            follow(b,p.tone*.01f,speed);
            follow(mix,p.enabled?p.wet*.01f:0.f,speed);
            if ((!p.enabled || p.wet==0) && mix<.00001f) mix=0;
            float l=out[2*i],r=out[2*i+1];
            if(extension) {
                const auto y=extension->render(extensionState,{rate,beat-std::floor(beat),bpm/(60.*rate),a,b,l,r});
                out[2*i]=l+mix*(y.left-l);
                out[2*i+1]=r+mix*(y.right-r);
                continue;
            }
            float peak=id==10?std::max(std::abs(side[2*i]),std::abs(side[2*i+1])):std::max(std::abs(l),std::abs(r));
            follow(envelope,peak,peak>envelope?(id==2?1.f:std::min(1.f,1800/rate)):(2+50*b)/rate);

            if(id==39 || id==40) {
                detect((l+r)*.5f);
                float span=id==40?.052f:.025f+.075f*b;
                // Align the two read heads an integer number of input periods apart.
                if(fundamental>0) span=2*std::max(1.f,std::round(span*fundamental*.5f))/fundamental;
                follow(window,span,50/rate);
                float ratio=id==40?correction:std::exp2(2*a-1);
                head+=(1-ratio)/(rate*window);
                head-=std::floor(head);
            }
            for(int ch=0;ch<2;++ch) {
                float x=ch?r:l;
                float pulse=float(beat-std::floor(beat));
                float y=id<=16?dynamics(channels[ch],x,envelope,pulse):creative(ch,x,ch?l:r,pulse);
                out[2*i+ch]=x+mix*(y-x);
            }
            if(id>=17) {
                phase+=(id==20?.73f:.1f+7*b)/rate;
                phase-=std::floor(phase);
                if(++pos==int(ring.size())) pos=0;
                valid=std::min(valid+1,int(ring.size()));
            }
        }
    }
};
}
