#include "instrument.hpp"
#include <cassert>
#include <set>
using namespace pocket::instrument;

int main() {
    static_assert(Kind == 42 && Fields == 63);
    std::set<long> signatures;
    for (int model : std::array<int,7>{Flux, Citron, Halo, Prism, Meridian, Volt, 8}) {
        VoiceState s;
        s.p[Kind] = model;
        s.p[Key] = s.p[Previous] = 60;
        s.p[Velocity] = 110;
        s.p[Voices] = 5;
        s.p[Cutoff] = 80;
        s.p[Decay] = 120;
        s.p[Attack] = 5;
        s.p[Release] = 50;
        s.p[Sustain] = 70;
        s.p[Osc1] = 2;
        s.p[Osc1+1] = 90;
        s.p[Osc2+1] = 70;
        s.p[Osc3+1] = 50;
        s.p[Blend] = 70;
        s.p[Spread] = 80;
        s.p[Detune] = 17;
        s.p[Resonance] = 100;
        for (int id = 0; id < (model == Meridian ? 128 : 1); ++id) {
            s.p[Program] = id;
            s.setup(48000,4800,48000);
            double energy = 0;
            float l,r;
            for (int i=0; i<s.total; ++i) {
                s.render(i,nullptr,l,r);
                assert(std::isfinite(l) && std::isfinite(r));
                energy += l*l + r*r;
            }
            assert(energy > .01 && l == 0 && r == 0);
            if (model == Meridian) signatures.insert(long(energy*1e6));
        }
    }
    assert(signatures.size() == 128);
}
