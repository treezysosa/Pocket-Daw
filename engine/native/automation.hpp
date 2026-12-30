#pragma once
#include "effects.hpp"
#include "clock.hpp"
#include <atomic>

namespace pocket {
struct Point { int tick,value,curve; };
struct Envelope {
    int channel,target;
    std::vector<Point> points;
    static constexpr int absent=-32768;
    int at(double tick) const noexcept {
        auto next=std::upper_bound(points.begin(),points.end(),tick,
            [](double t,const Point& p){return t<p.tick;});
        if(next==points.begin()) return absent;
        const auto& a=*(next-1);
        if(next==points.end() || a.curve==2) return a.value;
        double x=(tick-a.tick)/(next->tick-a.tick);
        if(a.curve==1) x=x*x*(3-2*x);
        if(a.curve==3) x*=x;
        return int(std::floor(a.value+(next->value-a.value)*x+.5));
    }
};

struct Values {
    std::array<int,57> v;
    Values() { v.fill(Envelope::absent); }
    int get(int id,int fallback) const noexcept { return v[id]==Envelope::absent?fallback:v[id]; }
    fx::Controls effect(uint64_t word,int index) const noexcept {
        fx::Controls p(word);
        if(v[index]!=Envelope::absent) { p.amount=v[index]; p.beats=0; }
        p.tone=get(index+1,p.tone);
        p.wet=get(index+2,p.wet);
        return p;
    }
};

// Frozen with the playback snapshot. Only the audio callback changes the evaluated values.
struct Automation {
    std::vector<Envelope> lanes;
    std::array<Values,72> channels;
    int previous=-1;
    void evaluate(double tick,int overrideWord=0) noexcept {
        if(previous) {
            if(previous>0) channels[previous>>22].v[(previous>>16)&63]=Envelope::absent;
            previous=0;
        }
        for(const auto& lane:lanes) channels[lane.channel].v[lane.target]=lane.at(tick);
        if(overrideWord>0) {
            previous=overrideWord;
            channels[previous>>22].v[(previous>>16)&63]=(previous&65535)-32768;
        }
    }
};
}
