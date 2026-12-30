#pragma once
#include "instrument.hpp"
#include <atomic>

namespace pocket {
// UI and Android MIDI events are serialized on the main thread. The Oboe
// callback consumes fixed-size commands without allocating or taking locks.
class Live {
    using Packet=instrument::Packet;
    struct Event { int token, group; Packet packet; };
    struct Slot {
        int token=0,group=0;
        int64_t age=0;
        instrument::VoiceState voice;
        const Wave* source=nullptr;
    };
    std::array<Event,256> queue{};
    std::array<Slot,32> pool{};
    std::atomic<unsigned> read{0},write{0};
    std::atomic<bool> overflow{false};
    int rate=48000;
    void release(Slot& s,int frames) {
        if(!s.token) return;
        s.voice.gate=std::min(s.voice.gate,s.age);
        s.voice.total=std::min(s.voice.total,s.age+frames);
    }
    void apply(const Event& e,const std::vector<Wave>& waves) {
        using namespace instrument;
        const auto& p=e.packet;
        if(e.token<=0) {
            for(auto& s:pool) if(!e.token || s.token==-e.token) {
                if(e.token) {
                    const auto end=std::max<int64_t>(s.age,rate/40);
                    s.voice.gate=std::min(s.voice.gate,end);
                    s.voice.total=std::min(s.voice.total,end+s.voice.p[Release]*rate/1000);
                } else
                    release(s,rate/200);
            }
            return;
        }
        if(p[Sample]>=int(waves.size()) || p[Start]<0 || p[End]>10000 || p[Start]>=p[End] ||
            p[Voices]<1 || p[Voices]>7 || p[Program]<0 || p[Program]>127 ||
            p[Key]<0 || p[Key]>127 || p[Kind]<Flux || (p[Kind]>Volt && !pocket::sdk::find(pocket::sdk::Kind::Voice,p[Kind]))) return;
        int limit=p[Kind]==Citron?1:std::clamp(p[Poly],1,32);
        Slot* chosen=nullptr;
        for(int i=0;i<32;++i) {
            auto& s=pool[i];
            if(e.group && s.group==e.group && s.token!=e.token) release(s,rate/500);
            if(i<limit && (!chosen || (chosen->token && (!s.token || s.age>chosen->age)))) chosen=&s;
        }
        auto& s=*chosen;
        s.token=e.token; s.group=e.group; s.age=0;
        s.source=p[Sample]<0?nullptr:&waves[p[Sample]];
        s.voice.p=p;
        s.voice.setup(rate,int64_t(rate)*600,INT64_MAX,s.source);
    }
public:
    std::atomic<int> bend{0},mod{0};
    void reset(int hz) {
        rate=hz;
        read=0; write=0; overflow=false; bend=mod=0;
        for(auto& s:pool) s.token=0;
    }
    bool push(int token,int group,const Packet& packet={}) noexcept {
        auto w=write.load(std::memory_order_relaxed);
        if(w-read.load(std::memory_order_acquire)>=queue.size()) {
            overflow.store(true);
            return false;
        }
        queue[w%queue.size()]={token,group,packet};
        write.store(w+1,std::memory_order_release);
        return true;
    }
    void render(float* out,int count,const std::vector<Wave>& waves) noexcept {
        using namespace instrument;
        auto r=read.load(std::memory_order_relaxed);
        const auto w=write.load(std::memory_order_acquire);
        if(overflow.exchange(false)) {
            for(auto& s:pool) release(s,rate/200);
        } else {
            while(r!=w) apply(queue[r++%queue.size()],waves);
        }
        read.store(w,std::memory_order_release);
        const int pitchWheel=bend.load(),wheel=mod.load();
        for(auto& s:pool) {
            if(!s.token) continue;
            auto& voice=s.voice;
            auto& p=voice.p;
            if(p[Bend]!=pitchWheel) {
                p[Bend]=pitchWheel;
                voice.hz=pitch(p[Key]+pitchWheel/4096.);
                if(s.source) voice.sampleRate=double(s.source->rate)/rate*voice.hz/pitch(p[Root]-p[Tune]);
            }
            p[Mod]=wheel;
            float gain=p[Gain]/10000.f;
            for(int i=0;i<count && s.age<voice.total;++i) {
                float l,r;
                voice.render(s.age++,s.source,l,r);
                out[2*i]+=l*gain*(1-std::max(0,p[Pan])*.01f);
                out[2*i+1]+=r*gain*(1+std::min(0,p[Pan])*.01f);
            }
            if(s.age>=voice.total) s.token=0;
        }
    }
};
}
