#pragma once
#include "effects.hpp"
#include <atomic>

namespace pocket {
struct CaptureClock {
    int64_t lead=0, punch=0, length=0;
    int64_t songFrame(int64_t frame) const {
        frame-=lead;
        return length && frame>=punch ? punch+(frame-punch)%length : frame;
    }
    int chunk(int64_t local,int count) const {
        if(local<0) return int(std::min<int64_t>(-local,count));
        return length ? int(std::min<int64_t>(punch+length-local,count)) : count;
    }
};

// Single capture producer and single Oboe consumer. Never wait for the device.
struct Monitor {
    static constexpr unsigned capacity=2048;
    std::array<std::array<float,2>,capacity> ring{};
    std::atomic<unsigned> head{0},tail{0};
    fx::Processor tune;
    void reset(int mask) {
        head=tail=0;
        tune.prepare(48000,120);
        tune.scale(mask);
    }
    void push(const int16_t* samples,int frames,int channels,uint64_t settings,int level) {
        if(frames<1 || frames>512 || channels<1 || channels>2) return;
        std::array<float,1024> block;
        for(int i=0;i<frames;++i) {
            block[2*i]=samples[channels*i]/32768.f;
            block[2*i+1]=samples[channels*i+channels-1]/32768.f;
        }
        tune.process(block.data(),block.data(),frames,0,fx::Controls(settings));
        // A muted pitch guide must never enqueue microphone audio.
        if(level<=0) return;
        unsigned w=head.load(std::memory_order_relaxed),r=tail.load(std::memory_order_acquire);
        const float gain=std::clamp(level,0,100)*.01f;
        for(int i=0;i<frames && w-r<capacity;++i,++w)
            ring[w%capacity]={gain*block[2*i],gain*block[2*i+1]};
        head.store(w,std::memory_order_release);
    }
    void add(float* output,int frames) {
        unsigned r=tail.load(std::memory_order_relaxed),w=head.load(std::memory_order_acquire);
        for(int i=0;i<frames && r!=w;++i,++r) {
            auto v=ring[r%capacity];
            for(int j=0;j<2;++j) output[2*i+j]=std::clamp(output[2*i+j]+v[j],-1.f,1.f);
        }
        tail.store(r,std::memory_order_release);
    }
};
}
