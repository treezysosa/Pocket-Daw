#pragma once
#include "instrument.hpp"
#include <atomic>
#include <algorithm>

namespace pocket {
// One callback writer. The main thread drains the queue and resets it only
// after closing the stream. Drop blocks instead of delaying the device.
class MasterTap {
    static constexpr unsigned capacity=131072;
    std::array<float,capacity> queue{};
    std::atomic<unsigned> head{0},tail{0};
    float mono=0,ref=0;
public:
    std::atomic<int> flags{0},drops{0};
    void reset() { head=tail=0; mono=ref=0; drops=0; }
    void process(float* samples,int n,int rate,int64_t first,const Wave* reference,int mode) noexcept {
        if(!mode && mono==0 && ref==0) return;
        const float speed=200.f/rate;
        for(int i=0;i<n;++i) {
            float& l=samples[2*i];
            float& r=samples[2*i+1];
            ref+=speed*(((mode&8) && reference?1.f:0.f)-ref);
            mono+=speed*((mode&4?1.f:0.f)-mono);
            if(ref<.000001f) ref=0;
            if(mono<.000001f) mono=0;
            if(ref && reference && !reference->data.empty()) {
                const int ch=reference->channels;
                const int frames=int(reference->data.size())/ch;
                const double pos=std::fmod(double(first+i)*reference->rate/rate,frames);
                const int k=int(pos);
                auto read=[&](int c) {
                    const auto& d=reference->data;
                    return float((d[k*ch+c]*(1-(pos-k))+d[((k+1)%frames)*ch+c]*(pos-k))/32768.);
                };
                l+=ref*(read(0)-l);
                r+=ref*(read(ch-1)-r);
            }
            float mid=.5f*(l+r);
            l+=mono*(mid-l);
            r+=mono*(mid-r);
            if(mode&16) {
                auto pcm=[](float x) { return std::round(std::clamp(x,-1.f,1.f)*32767.f)/32767.f; };
                l=pcm(l); r=pcm(r);
            }
        }
        if(!(mode&1)) return;
        const auto h=head.load(std::memory_order_relaxed);
        if(h-tail.load(std::memory_order_acquire)+2*n>capacity) { ++drops; return; }
        for(int i=0;i<2*n;++i) queue[(h+i)%capacity]=samples[i];
        head.store(h+2*n,std::memory_order_release);
    }
    int read(float* out,unsigned limit) {
        const auto t=tail.load(std::memory_order_relaxed);
        const auto num=std::min(limit,head.load(std::memory_order_acquire)-t);
        for(unsigned i=0;i<num;++i) out[i]=queue[(t+i)%capacity];
        tail.store(t+num,std::memory_order_release);
        return int(num);
    }
};
}
