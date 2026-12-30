#include "live.hpp"
#include <cassert>
using namespace pocket::instrument;
int main() {
    pocket::Live live;
    live.reset(48000);
    Packet p{};
    p[Key]=p[Previous]=60; p[Velocity]=110; p[Voices]=2; p[Poly]=8;
    p[Cutoff]=80; p[Decay]=120; p[Attack]=5; p[Release]=50;
    p[Sustain]=70; p[Osc1]=2; p[Gain]=8000; p[End]=10000; p[Sample]=-1;
    auto block=[&] {
        float out[512]{};
        live.render(out,256,{});
        double energy=0;
        for(float v:out) { assert(std::isfinite(v)); energy+=v*v; }
        return energy;
    };
    assert(block()==0);
    live.push(1,0,p);
    p[Key]=64;
    live.push(2,0,p);
    live.push(-1,0);
    assert(block()>0);
    for(int i=0;i<20;++i) block();
    assert(block()>0);
    live.push(-2,0);
    for(int i=0;i<20;++i) block();
    assert(block()==0);
    live.push(3,0,p);
    assert(block()>0);
    for(int i=0;i<256;++i) assert(live.push(4+i,0,p));
    assert(!live.push(260,0,p));
    block();
    assert(block()==0);
}
