#pragma once
#include "plugin.hpp"

namespace pocket::sdk {
// Stereo phase modulation with a decaying modulator.
inline Stereo lumen(State& s,const Frame& f) noexcept {
    const double t=s.memory[0];
    s.memory[0]+=1./f.rate;
    const double angle=6.283185307179586*f.phase;
    const double depth=4*f.first*std::exp(-t*(.4+7*f.second))*std::max(0.,1.-6*f.increment);
    return {float(std::sin(angle+depth*std::sin(2*angle))),
            float(std::sin(angle+depth*std::sin(2*angle+.16)))};
}
// Soft saturation of the high band above a variable crossover.
inline Stereo ember(State& s,const Frame& f) noexcept {
    const double k=1-std::exp(-6.283185307179586*(160+5400*f.second)/f.rate);
    auto channel=[&](int c,float sample) {
        double& low=s.memory[c];
        low+=k*(sample-low);
        return float(low+std::tanh((sample-low)*(1+8*f.first)));
    };
    return {channel(0,f.left),channel(1,f.right)};
}
inline constexpr Module registry[]={
    {api,1,0,Kind::Voice,8,"studio.pocket.lumen","Lumen","Phase modulation",lumen},
    {api,1,0,Kind::Insert,41,"studio.pocket.ember","Ember","Harmonic exciter",ember}
};
static_assert(valid(registry),"Incompatible or duplicate module");
inline const Module* find(Kind kind,int slot) noexcept {
    for(const auto& m:registry) if(m.kind==kind && m.slot==slot) return &m;
    return nullptr;
}
inline bool probe(const Module& module) noexcept {
    State state{};
    double energy=0;
    for(int i=0;i<256;++i) {
        Frame f{48000.,(i%100)*.01,.01,.6f,.3f,.25f,-.25f};
        const auto y=module.render(state,f);
        if(!std::isfinite(y.left) || !std::isfinite(y.right)) return false;
        energy+=std::abs(y.left-f.left)+std::abs(y.right-f.right);
    }
    return energy>.001;
}
}
