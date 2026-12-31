#pragma once
#include "automation.hpp"
#include "instrument.hpp"
#include <algorithm>
#include <vector>

namespace pocket {
struct Region {
    int step, length, offset, source, mask, note, gain, pan;
    bool reverse, loop, fade;
    int64_t begin = 0, end = 0;
    double phase = 0;
    int64_t tick = 0;
    int synth = -1;
    int lane = 0;
    int velocity = 0, bend = 0, modulation = 0, pressure = 0, voice = 0;
};

struct Song {
    int reference=-1;
    Automation automation;
    Envelope tempoLane{71,57,{}};
    TempoMap timeline;
    void prepareTempo(int hz,int tempo) {
        timeline.start(hz,tempo);
        const auto& points=tempoLane.points;
        for(size_t i=0;i<points.size();++i) {
            const auto& p=points[i];
            timeline.append(p.tick,p.value,hz);
            if(i+1==points.size() || p.curve==2) continue;
            const int span=points[i+1].tick-p.tick;
            const int n=std::min({span,128,2*std::abs(points[i+1].value-p.value)});
            for(int j=1;j<n;++j) {
                const int t=p.tick+int(int64_t(span)*j/n);
                timeline.append(t,tempoLane.at(t),hz);
            }
        }
    }
    std::vector<Wave> waves;
    bool streamError() const noexcept {
        for(const auto& wave:waves) if(wave.stream && wave.stream->error()) return true;
        return false;
    }
    int lanes = 1;
    size_t assigned = 0;
    std::vector<Region> regions;
    // Monotone prefix lets the callback skip expired events without a cursor or allocation.
    std::vector<int64_t> latestEnd;
    int rate = 48000;
    double stepFrames = 6000;

    std::vector<instrument::VoiceState> voices;
    void addInstrument(int64_t tick, instrument::Packet packet) {
        using namespace instrument;
        Region c{0,packet[Duration],0,-3,0,packet[Key],packet[Gain],packet[Pan],false,false,bool(packet[Fade])};
        c.tick = tick;
        c.synth = int(voices.size());
        voices.emplace_back();
        voices.back().p = packet;
        regions.push_back(c);
    }
    const Wave* sourceFor(const instrument::Packet& p) const {
        int index = p[instrument::Sample];
        return index < 0 ? nullptr : &waves[index];
    }

    void setup(int hz, int tempo) {
        prepareTempo(hz,tempo);
        rate = hz;
        stepFrames = 15.0 * hz / tempo;
        for (auto& c : regions) {
            if (c.synth >= 0) {
                auto& v = voices[c.synth];
                c.begin = timeline.frame(c.tick);
                int limit = v.p[instrument::Limit];
                v.setup(hz, timeline.frame(c.tick+c.length)-c.begin,
                    limit ? timeline.frame(c.tick+limit)-c.begin : INT64_MAX, sourceFor(v.p));
                c.end = c.begin + v.total;
                continue;
            }
            if (c.source == -2) {
                c.begin = timeline.frame(c.tick);
                c.end = timeline.frame(c.tick + c.length);
                c.phase = 6.283185307179586 * 440 *
                    std::exp2((c.note - 69 + c.bend / 4096.) / 12.) / hz;
                continue;
            }
            c.begin = timeline.frame(c.step * 240LL);
            c.end = timeline.frame((c.step + c.length) * 240LL);
            c.phase = 6.283185307179586 * 440 * std::exp2((c.note - 69) / 12.0) / hz;
        }
        std::sort(regions.begin(), regions.end(), [](auto& a, auto& b) { return a.begin < b.begin; });
        latestEnd.resize(regions.size());
        int64_t last = 0;
        for (size_t i = 0; i < regions.size(); ++i) {
            last = std::max(last, regions[i].end);
            latestEnd[i] = last;
        }
    }

    void mix(float* out, int count, int64_t frame, float** buses=nullptr,int ride=0) noexcept {
        automation.evaluate(timeline.tick(frame),ride);
        const auto first = std::upper_bound(latestEnd.begin(), latestEnd.end(), frame);
        for (size_t k = first - latestEnd.begin(); k < regions.size(); ++k) {
            const auto& c = regions[k];
            float* destination=buses?buses[c.lane]:out;
            if (c.begin >= frame + count) break;
            if (c.end <= frame) continue;
            const float gain = c.gain / 10000.f;
            const float left = gain * (1 - std::max(0, c.pan) / 100.f);
            const float right = gain * (1 + std::min(0, c.pan) / 100.f);
            if(c.synth>=0) voices[c.synth].automate(automation.channels[c.lane],frame<=c.begin);
            const auto stop = std::min(frame + count, c.end);
            for (auto f = std::max(c.begin, frame); f < stop; ++f) {
                const double pos = f - c.begin + c.offset * stepFrames;
                float l, r;
                if (c.synth >= 0) {
                    auto& v = voices[c.synth];
                    v.render(f-c.begin, sourceFor(v.p), l, r);
                } else if (c.voice != 0) {
                    l = r = voiceSample(c.voice, c.phase * rate / 6.283185307179586,
                        f - c.begin, c.end - f - 1, rate) * c.velocity / 127.f;
                } else if (c.source == -2) {
                    const auto t = f - c.begin;
                    const double env = std::min({1., t * 250. / rate, (c.end - f - 1) * 120. / rate});
                    double angle = t * c.phase;
                    if (c.modulation)
                        angle += c.modulation / 127. * std::sin(31.4159265359 * t / rate);
                    const double level = .26 * c.velocity / 127. * (1 + c.pressure / 254.);
                    l = r = float(level * env * std::sin(angle));
                } else if (c.source < 0) {
                    const auto n = tempoLane.points.empty()?int64_t(pos/stepFrames):
                        int64_t(std::floor(timeline.tick(f)/240.))-c.step+c.offset;
                    const int step = int(n % 16);
                    if (!(c.mask & (1 << (c.reverse ? 15 - step : step)))) continue;
                    const double t = tempoLane.points.empty()?pos-n*stepFrames:
                        double(f-timeline.frame((n+c.step-c.offset)*240.));
                    const double env = std::min(1., t * 500 / rate) * std::max(0.,1 - t / stepFrames);
                    l = r = float(.34 * env * env * std::sin(t * c.phase));
                } else {
                    const auto& w = waves[c.source];
                    auto* stream=w.stream.get();
                    const int size = stream ? stream->size() : int(w.data.size()) / w.channels;
                    double x = pos * w.rate / rate;
                    if (!c.loop && x >= size) break;
                    const int64_t cycle=stream && c.loop ? int64_t(x/size) : 0;
                    if (c.loop) x = std::fmod(x, size);
                    const int k = int(x);
                    const auto* pair=stream?stream->at(k,cycle):nullptr;
                    if(stream && !pair) continue;
                    auto sample = [&](int channel) {
                        auto read = [&](int i) {
                            if(pair) return pair[(i-k)*w.channels+channel];
                            return w.data[(c.reverse ? size - 1 - i : i) * w.channels + channel];
                        };
                        int a = read(k), b = read(std::min(k + 1, size - 1));
                        return float((a + (b - a) * (x - k)) / 32768.);
                    };
                    l = sample(0);
                    r = sample(w.channels - 1);
                }
                const auto i = 2 * (f - frame);
                const auto edge = std::min(f - c.begin, c.end - f - 1);
                const float env = c.fade ? float(std::min(1., edge / stepFrames)) : 1.f;
                destination[i] += l * left * env;
                destination[i + 1] += r * right * env;
            }
        }
        if (!buses) for (int i = 0; i < 2 * count; ++i) out[i] = std::clamp(out[i], -1.f, 1.f);
    }
};
}
