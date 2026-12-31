#pragma once
#include "sdk/modules.hpp"
#include "rack.hpp"
#include "automation.hpp"
#include <array>
#include <memory>
#include "pcm_stream.hpp"
#include <cmath>

namespace pocket {
struct Wave {
    int channels, rate;
    std::vector<int16_t> data;
    float normal = 1;
    std::shared_ptr<PcmStream> stream{};
};

namespace instrument {
// Matches Param and instrumentPacket in the Kotlin engine.
enum Field { Attack, Decay, Sustain, Release, Cutoff, Resonance, Filter, Rate, Depth,
    Glide, Voices, Detune, Spread, Blend, Drive, Env, Accent, Program, Bank,
    Osc1, Osc2 = 25, Osc3 = 31, Sync = 37, Arp, Rotate, Channel, Poly,
    Kind, Duration, Key, Velocity, Bend, Pressure, Mod, Pan, Gain, Previous,
    MidiChannel, Sample, Root, Start, End, Tune, Loop, Reverse, Normalize, Fade, Limit, Fields };
enum Model { Flux, Atlas, Meridian, Citron, Halo, Mosaic, Prism, Volt };
using Packet = std::array<int, Fields>;
constexpr double tau = 6.283185307179586;

inline double pitch(double key) { return 440 * std::exp2((key-69)/12); }
inline double fraction(double x) { return x-std::floor(x); }
inline double blep(double x, double delta) {
    if (x < delta) { x /= delta; return 2*x-x*x-1; }
    if (x > 1-delta) { x = (x-1)/delta; return x*x + 2*x + 1; }
    return 0;
}
inline double oscillator(int type, double x, double delta, uint32_t seed) {
    switch (type) {
        case 0: return std::sin(tau*x);
        case 1: return 1-4*std::abs(x-.5);
        case 2: return 2*x-1-blep(x,delta);
        case 3: return (x < .5 ? 1 : -1) + blep(x,delta)-blep(fraction(x+.5),delta);
        default: return scramble(seed*0x9e3779b9u)/2147483648.-1;
    }
}

// Topology-preserving state variable filter, one state per channel per voice.
struct FilterState {
    double a = 0, b = 0;
    double process(double x, double g, double damping, int mode) noexcept {
        const double band = (a + g*(x-b))/(1+g*(g+damping));
        const double low = b + g*band;
        a = 2*band-a;
        b = 2*low-b;
        return mode == 0 ? low : mode == 1 ? x-damping*band-low : band;
    }
};

struct VoiceState {
    sdk::State extensionState{};
    const sdk::Module* extension=nullptr;
    Packet p{};
    int rate = 0;
    int64_t gate = 0, total = 0;
    double hz = 0, from = 0, attack = 0, decay = 0, sustain = 0, fixedG = 0;
    std::array<double,7> phases{}, ratios{};
    FilterState left{}, right{};
    int sampleStart = 0, sampleCount = 0;
    double sampleRate = 0;

    double cutoff=0,resonance=0,ratio=1,modulation=0;
    double goalG=0,goalRes=0,goalRatio=1,goalMod=0;
    bool automated=false;
    void automate(const Values& values,bool fresh) noexcept {
        if(!automated && values.v[5]==Envelope::absent && values.v[6]==Envelope::absent &&
            values.v[7]==Envelope::absent && values.v[8]==Envelope::absent) return;
        automated=true;
        goalG=values.get(5,p[Cutoff]);
        goalRes=values.get(6,p[Resonance]);
        goalRatio=std::exp2(values.get(7,0)/1200.);
        goalMod=values.get(8,p[Mod]);
        if(fresh) {
            cutoff=goalG; resonance=goalRes; ratio=goalRatio; modulation=goalMod;
        }
    }
    double coefficient(double cutoff) const {
        return std::tan(3.141592653589793 * std::min(.43, 40.*std::exp2(cutoff*.09)/rate));
    }
    double envelope(int64_t age) const {
        if (age < attack) return age / attack;
        return sustain + (1-sustain) * std::max(0.,1-(age-attack)/decay);
    }
    void setup(int sr, int64_t frames, int64_t limit, const Wave* wave = nullptr) {
        rate = sr;
        extensionState={};
        extension=sdk::find(sdk::Kind::Voice,p[Kind]);
        gate = std::max<int64_t>(1,frames);
        total = std::min<int64_t>(limit, gate + int64_t(p[Release])*rate/1000);
        gate = std::min(gate, std::max<int64_t>(1,total - rate/500));
        attack = std::max(1., p[Attack]*rate*.001);
        decay = std::max(1., p[Decay]*rate*.001);
        sustain = p[Sustain]*.01;
        hz = pitch(p[Key]+p[Bend]/4096.);
        from = pitch(p[Previous]);
        automated=false;
        cutoff=p[Cutoff]; resonance=p[Resonance]; ratio=1; modulation=p[Mod];
        fixedG = coefficient(p[Cutoff]);
        left = {}; right = {};
        phases.fill(0);
        for (int i = 0; i < 7; ++i) {
            double spread = i == 0 ? 0. : (i%2 ? -1 : 1) * ((i+1)/2) / double(std::max(1,p[Voices]/2));
            ratios[i] = std::exp2(spread * p[Detune] / 1200.);
            phases[i] = fraction(i * .173);
        }
        if (p[Kind] == Prism) for (int i = 0; i < 3; ++i) {
            const int k = Osc1 + 6*i;
            ratios[i] = std::exp2((p[k+2]+p[k+3]*.01)/12.);
            phases[i] = p[k+5]/360.;
        }
        if (wave) {
            const int64_t count = wave->data.size()/wave->channels;
            sampleStart = int(count*p[Start]/10000);
            sampleCount = std::max(1,int(count*p[End]/10000)-sampleStart);
            sampleRate = double(wave->rate)/rate * hz / pitch(p[Root]-p[Tune]);
        }
    }

    // Sixteen GM families. Each eight-program group varies its partials and envelope.
    double program(double t, double x, double delta, int64_t age) const {
        const int id = p[Program], family = id/8, variant = id%8;
        if (p[MidiChannel] == 9) {
            int key = p[Key];
            int drum = key <= 36 ? 1 : key == 39 ? 5 : key == 38 || key == 40 ? 2 :
                key == 42 || key == 44 ? 3 : key == 46 || (key >= 49 && key <= 59) ? 4 : 6;
            return 2 * voiceSample(drum, hz, age, total-age-1, rate);
        }
        const double angle = tau*x;
        const double v = variant / 7.;
        const double a = std::sin(angle);
        const double b = std::sin(angle*(2+variant%4));
        const double bright = oscillator(2,x,delta,0);
        const double noise = oscillator(4,x,delta,uint32_t(age));
        const double pluck = std::exp(-(2+v*5)*t);
        double value;
        switch (family) {
            case 0: value = (.78*a+.30*b*pluck)*std::exp(-1.4*t); break;
            case 1: value = std::sin(angle+(1+v*3)*pluck*std::sin(tau*hz*t*2.71))*pluck; break;
            case 2: value = .65*a+.3*b+.2*std::sin(angle*4); break;
            case 3: value = (.6*a+.6*bright+.24*b)*pluck; break;
            case 4: value = .82*a+.24*oscillator(3,x,delta,0)*pluck; break;
            case 5: value = (bright+.25*b)*std::min(1.,t*24); break;
            case 6: value = (.6*bright+.36*std::sin(angle+.5*std::sin(t*9)))*std::min(1.,t*10); break;
            case 7: value = std::tanh((1+v*3)*a+.38*bright)*std::min(1.,t*35); break;
            case 8: value = .58*oscillator(3,x,delta,0)+.32*a+.08*noise; break;
            case 9: value = .83*a+.12*noise+.12*b; break;
            case 10: value = .52*bright+.45*oscillator(3,x,delta,0); break;
            case 11: value = std::sin(angle+.6*std::sin(t*3))*std::min(1.,t*5); break;
            case 12: value = std::sin(angle+3*std::sin(angle*2+t*8)); break;
            case 13: value = (a+.46*std::sin(angle*5))*pluck; break;
            case 14: value = (.65*a+.4*noise)*std::exp(-16*t); break;
            default: value = (.62*noise+.33*std::sin(angle+t*t*600))*std::exp(-3*t);
        }
        return (value + (.04+.19*v)*b) * (.86 + .09*p[Bank]);
    }

    void render(int64_t age, const Wave* wave, float& l, float& r) noexcept {
        const double t = double(age)/rate;
        if(automated) {
            const double k=200./rate;
            cutoff+=k*(goalG-cutoff); resonance+=k*(goalRes-resonance);
            ratio+=k*(goalRatio-ratio); modulation+=k*(goalMod-modulation);
        }
        const double vibrato = std::sin(tau*p[Rate]*.1*t) * (p[Depth]*.0004 + (automated?modulation:p[Mod])*.00008);
        const double glide = p[Glide] ? std::max(0.,1-1000*t/p[Glide]) : 0.;
        const double delta = std::clamp((hz+(from-hz)*glide)*ratio*(1+vibrato)/rate, .000001, .48);
        const double x = phases[0];
        double a = 0, b = 0;
        auto add = [&](double v, double pan) {
            a += v*(1-std::max(0.,pan)); b += v*(1+std::min(0.,pan));
        };
        double g = automated?coefficient(cutoff):fixedG;
        if (wave) {
            double pos = age * sampleRate;
            if (p[Loop]) pos = std::fmod(pos,sampleCount);
            if (pos < sampleCount) {
                int i = int(pos);
                auto read = [&](int channel) {
                    auto at = [&](int j) {
                        int k = sampleStart + (p[Reverse] ? sampleCount-1-j : j);
                        return wave->data[k*wave->channels+channel];
                    };
                    const double u = at(i), v = at(std::min(i+1,sampleCount-1));
                    return (u + (v-u)*(pos-i))/32768. * (p[Normalize] ? wave->normal : 1.);
                };
                a = read(0); b = read(wave->channels-1);
            }
        } else if (extension) {
            const auto y=extension->render(extensionState,{double(rate),x,delta,p[Blend]*.01f,p[Drive]*.01f,0,0});
            a=y.left; b=y.right;
            phases[0]=fraction(x+delta);
        } else if (p[Kind] == Volt) {
            const int pad = (p[Key]+12) % 16;
            const int model = pad%8 + 1;
            constexpr int roots[] = {36,38,42,46,39,45,36,60};
            a = b = 2*voiceSample(model, pitch(roots[model-1]+p[Tune]+(pad/8)*5), age, total-age-1, rate);
        } else if (p[Kind] == Meridian) {
            a = b = program(t,x,delta,age);
        } else if (p[Kind] == Citron) {
            const double accent = p[Velocity] >= 100 ? p[Accent]*.01 : 0.;
            const double sweep = std::exp(-age/decay);
            g = coefficient(std::min(100.,cutoff+(p[Env]*.7+accent*18)*sweep));
            a = b = oscillator(p[Osc1],x,delta,0)*(1+accent*.6);
        } else if (p[Kind] == Prism) {
            const bool reset = p[Sync] && phases[0]+delta*ratios[0] >= 1.;
            for (int i = 0; i < 3; ++i) {
                int k = Osc1 + i*6;
                double inc = std::min(.48,delta*ratios[i]);
                add(oscillator(p[k],phases[i],inc,uint32_t(age+i*457))*p[k+1]/210.,p[k+4]*.01);
                phases[i] = i && reset ? p[k+5]/360. : fraction(phases[i]+inc);
            }
        } else {
            for (int i = 0; i < p[Voices]; ++i) {
                double inc = std::min(.48,delta*ratios[i]);
                double v = oscillator(p[Kind] == Halo ? 2 : p[Osc1],phases[i],inc,uint32_t(age+i*127));
                if (p[Kind] == Flux) {
                    double second = oscillator(p[Osc2],fraction(phases[i]+.17),inc,uint32_t(age+431));
                    v = v*(1-p[Blend]*.01)+second*p[Blend]*.01;
                } else if (i) v *= p[Blend]*.01;
                add(v/std::sqrt(double(p[Voices])), i ? (i%2 ? -1 : 1)*p[Spread]*.01 : 0.);
                phases[i] = fraction(phases[i]+inc);
            }
        }
        if (p[Kind] == Citron || p[Kind] == Meridian) phases[0] = fraction(x+delta);
        const double damping = 1.65 - .015*resonance;
        a = left.process(a,g,damping,p[Filter]);
        b = right.process(b,g,damping,p[Filter]);
        if (p[Kind] == Citron) {
            a = b = std::tanh(a*(1+p[Drive]*.07));
        }
        double env = envelope(std::min(age,gate));
        if (age >= gate) env *= double(total-age-1)/std::max<int64_t>(1,total-gate);
        double gain = env * .32 * p[Velocity]/127. * (1+p[Pressure]/254.);
        l = float(a*gain); r = float(b*gain);
    }
};
}
}
