#pragma once
#include "automation.hpp"
#include <atomic>

namespace pocket::mix {
constexpr int groups=64, returns=68, rack=70, master=71, count=72, stride=512;
constexpr uint64_t unity=100ULL | (100ULL<<8) | (100ULL<<16) | (71ULL<<24) | (70ULL<<48);
using Buffer=std::array<float,stride>;

struct Strip {
    std::atomic<uint64_t> word{unity};
    std::array<std::atomic<uint64_t>,8> slots{};
    std::atomic<int> peak{0};
    std::vector<fx::Processor> processors;
    float gain=1,pan=0,width=1,sendA=0,sendB=0;
    bool fresh=true;
    std::atomic<int> requestedDelay{0};
    std::vector<float> alignment;
    size_t cursor=0;
    void prepare(int hz,int tempo) {
        fresh=true;
        cursor=0;
        alignment.assign(requestedDelay.load()*2,0.f);
        peak.store(0);
        size_t n=0;
        while(n<slots.size() && slots[n].load()) ++n;
        processors.resize(n);
        for(size_t i=0;i<n;++i) processors[i].prepare(hz,tempo,(slots[i].load()&255)>=17);
    }
    void run(const Values& values,Buffer& data,const Buffer& key,int frames,int64_t first,bool bypass) {
        for(size_t i=0;i<processors.size();++i) {
            auto p=values.effect(slots[i].load(),9+3*i);
            if(bypass) p.enabled=0;
            processors[i].process(data.data(),key.data(),frames,first,p);
        }
    }
};

class Mixer {
    float speed=.004f;
    std::array<Buffer,64> raw{};
    Buffer dryRack{}, silence{};
    int activeTracks=0;
    bool needsKeys=false;
public:
    std::array<Strip,count> strips{};
    std::array<Buffer,count> audio{};
    const Automation* automation=nullptr;
    Values defaults;
    bool bypassMaster=false;
    int stem=-1;
    Buffer stemAudio{};
    void reset() {
        automation=nullptr;
        for(auto& s:strips) {
            s.word.store(unity);
            s.requestedDelay.store(0);
            for(auto& slot:s.slots) slot.store(0);
        }
    }
    void prepare(int hz,int tempo) {
        speed=200.f/hz;
        // Processor lists stay fixed until the next prepare, even during bypass.
        needsKeys=false;
        for(auto& s:strips) {
            s.prepare(hz,tempo);
            needsKeys |= !s.processors.empty();
        }
    }
    void clear(int n,int tracks=groups) noexcept {
        // Only live input lanes and the eight shared buses can be written this block.
        for(int i=0;i<tracks;++i) std::fill_n(audio[i].data(),n*2,0.f);
        for(int i=groups;i<count;++i) std::fill_n(audio[i].data(),n*2,0.f);
    }
    void channel(int id,int n,int64_t first) noexcept {
        auto& s=strips[id];
        auto& data=audio[id];
        uint64_t w=s.word.load(std::memory_order_relaxed);
        int dest=w>>24&255, key=w>>48&255;
        if(dest<groups || dest>=returns || id>=groups) dest=master;
        const auto& values=automation?automation->channels[id]:defaults;
        const Buffer& side=key>=groups?dryRack:(key<activeTracks?raw[key]:silence);
        s.run(values,data,side,n,first,id==master && bypassMaster);
        if(!s.alignment.empty()) {
            for(int i=0;i<2*n;++i) {
                std::swap(data[i],s.alignment[s.cursor]);
                if(++s.cursor==s.alignment.size()) s.cursor=0;
            }
        }
        float g=(w>>56&1)?0.f:(w&255)*.01f;
        float p=(int(w>>8&255)-100)*.01f, width=(w>>16&255)*.01f;
        bool pre=w>>57&1;
        float a=(w>>56&1)?0.f:(w>>32&255)*.01f;
        float b=(w>>56&1)?0.f:(w>>40&255)*.01f;
        if(!(w>>56&1)) {
            g=values.get(0,w&255)*.01f;
            a=values.get(3,w>>32&255)*.01f;
            b=values.get(4,w>>40&255)*.01f;
        }
        p=values.get(1,int(w>>8&255)-100)*.01f;
        width=values.get(2,w>>16&255)*.01f;
        float maximum=0;
        // Inserts and delay lines above always advance, even on muted channels.
        // Keep the original mid/side rounding order and first-frame smoothing.
        const bool initial=s.fresh;
        const bool centered=p==0 && width==1 && a==0 && b==0;
        if(s.fresh && n>0) {
            fx::follow(s.gain,g,1.f);
            fx::follow(s.pan,p,1.f);
            fx::follow(s.width,width,1.f);
            fx::follow(s.sendA,a,1.f);
            fx::follow(s.sendB,b,1.f);
            s.fresh=false;
        }
        // Fades to zero can otherwise leave denormal state consuming CPU indefinitely.
        auto settle=[](float& state,float target) {
            if(target==0.f && std::abs(state)<1e-30f) state=0.f;
        };
        settle(s.gain,g); settle(s.pan,p); settle(s.width,width);
        settle(s.sendA,a); settle(s.sendB,b);
        const bool settled=centered && s.pan==0 && s.width==1 && s.sendA==0 && s.sendB==0;
        if(settled && id!=stem) {
            float* target=(id==master || id==rack)?data.data():audio[dest].data();
            const bool route=!(w>>59&1) || dest!=master;
            const bool moving=s.gain!=g;
            for(int i=0;i<2*n;i+=2) {
                if(moving && !(i==0 && initial)) fx::follow(s.gain,g,speed);
                const float mid=(data[i]+data[i+1])*.5f;
                const float side=(data[i]-data[i+1])*.5f;
                const float left=(mid+side)*s.gain, right=(mid-side)*s.gain;
                maximum=std::max(maximum,std::max(std::abs(left),std::abs(right)));
                if(target==data.data()) {
                    target[i]=left; target[i+1]=right;
                } else if(route) {
                    target[i]+=left; target[i+1]+=right;
                }
            }
        } else if(id<groups && id!=stem && s.pan==p && s.width==width &&
                  s.sendA==0 && s.sendB==0 && a==0 && b==0) {
            // Static stereo placement. Keep gain ramps and mid/side rounding intact.
            const float l=1-std::max(0.f,p), r=1-std::max(0.f,-p);
            const bool route=!(w>>59&1) || dest!=master;
            auto& target=audio[dest];
            const bool moving=s.gain!=g;
            for(int i=0;i<2*n;i+=2) {
                if(moving && !(i==0 && initial)) fx::follow(s.gain,g,speed);
                const float mid=(data[i]+data[i+1])*.5f;
                const float side=(data[i]-data[i+1])*.5f*s.width;
                const float left=(mid+side)*l*s.gain, right=(mid-side)*r*s.gain;
                maximum=std::max(maximum,std::max(std::abs(left),std::abs(right)));
                if(route) { target[i]+=left; target[i+1]+=right; }
            }
        } else for(int i=0;i<2*n;i+=2) {
            if(i!=0 || !initial) {
                fx::follow(s.gain,g,speed); fx::follow(s.pan,p,speed); fx::follow(s.width,width,speed);
                fx::follow(s.sendA,a,speed); fx::follow(s.sendB,b,speed);
            }
            float mid=(data[i]+data[i+1])*.5f, side=(data[i]-data[i+1])*.5f*s.width;
            for(int c=0;c<2;++c) {
                float input=(mid+(c?-side:side))*(1-std::max(0.f,c?-s.pan:s.pan));
                float value=input*s.gain;
                if(id==stem) stemAudio[i+c]=value;
                maximum=std::max(maximum,std::abs(value));
                if(id<returns) {
                    audio[returns][i+c]+=(pre?input:value)*s.sendA;
                    audio[returns+1][i+c]+=(pre?input:value)*s.sendB;
                }
                if(id==master) data[i+c]=value;
                else if(id!=rack) { if(!(w>>59&1) || dest!=master) audio[dest][i+c]+=value; }
                else data[i+c]=value;
            }
        }
        int v=int(10000*std::min(10.f,maximum));
        int prior=s.peak.load(std::memory_order_relaxed);
        if(v>prior) s.peak.store(v,std::memory_order_relaxed);
    }
    void sum(int n,int64_t first,int tracks) noexcept {
        activeTracks=tracks;
        if(needsKeys) {
            std::copy_n(audio[rack].data(),2*n,dryRack.data());
            for(int i=0;i<tracks;++i) std::copy_n(audio[i].data(),2*n,raw[i].data());
        }
        for(int i=0;i<tracks;++i) channel(i,n,first);
        for(int i=groups;i<=rack;++i) channel(i,n,first);
    }
    void finish(int n,int64_t first) noexcept {
        for(int i=0;i<2*n;++i) audio[master][i]+=audio[rack][i];
        channel(master,n,first);
    }
};
}
