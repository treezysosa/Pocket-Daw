#pragma once
#include "clock.hpp"
#include <algorithm>
#include <atomic>
#include <array>
#include <vector>

namespace pocket {
inline uint32_t scramble(uint32_t x) noexcept {
    x = (x ^ (x >> 16)) * 0x45d9f3bu;
    return x ^ (x >> 16);
}

inline int chanceRoll(uint32_t group, uint32_t cycle) noexcept {
    return int((scramble((group + 1) * 0x45d9f3bu + cycle * 0x9e3779b9u) >> 1) % 100);
}

// Original percussive oscillators. Noise depends only on source time, never block size.
inline float voiceSample(int voice, double hz, int64_t age, int64_t remaining, int rate) noexcept {
    constexpr double tau = 6.283185307179586;
    const double t = double(age) / rate;
    const double phase = tau * hz * t;
    const double edge = std::min({1., t * 3500., remaining * 400. / rate});
    double value;
    if (voice == 1 || voice == 6) {
        const double drop = voice == 1 ? .044 : .013;
        value = std::sin(phase + tau * hz * drop * (1 - std::exp(-65*t))) * std::exp(-13*t);
    } else if (voice == 7) {
        value = (.8 * std::sin(phase) + .2 * std::sin(phase * 2)) * std::exp(-3*t);
    } else if (voice == 8) {
        value = std::sin(phase + 1.4 * std::sin(phase * 3) * std::exp(-30*t)) * std::exp(-7*t);
    } else {
        auto noise = [](uint32_t n) {
            return double(scramble(n * 0x9e3779b9u)) / 2147483648. - 1;
        };
        const auto n = uint32_t(t * hz * 440.);
        const double hiss = (noise(n) - noise(n - 1)) * .5;
        if (voice == 2)
            value = (.6 * std::sin(phase * 2.6) + .65 * noise(n)) * std::exp(-24*t);
        else if (voice == 5)
            value = noise(n) * (t < .036 ? std::exp(-135 * std::fmod(t,.012)) : std::exp(-35*(t-.036)));
        else
            value = (.85 * hiss + .15 * std::sin(phase * 53.3)) * std::exp(-(voice == 3 ? 72 : 16)*t);
    }
    return float(value * edge * .42);
}

struct Hit {
    int tick, duration, voice, key, velocity, pan, chance, group;
    double hz;
};

struct RackSequence {
    int ticks = 0;
    bool loop = false;
    std::vector<Hit> hits;

    void mix(float* out, int count, int64_t frame, int rate, int bpm,const TempoMap* map=nullptr) const noexcept {
        if (hits.empty() || ticks <= 0) return;
        const auto when=[&](int64_t t) { return map?map->frame(t):frameAtTick(t,bpm,rate); };
        const double firstTick=map?map->tick(frame):double(frame)*bpm*ppq/(60.*rate);
        const auto cycle = std::max<int64_t>(0, int64_t(firstTick / ticks) - 1);
        const auto last = frame + count;
        for (int64_t pass = cycle; loop || pass == 0; ++pass) {
            const int64_t base = pass * ticks;
            if (when(base) >= last) break;
            if (when(base + ticks) <= frame) continue;
            // No hit lasts longer than 480 ticks.
            auto it = std::lower_bound(hits.begin(), hits.end(), firstTick - base - 481.,
                [](const Hit& h, double limit) { return h.tick < limit; });
            for (; it != hits.end(); ++it) {
                const auto& h = *it;
                const auto start = when(base + h.tick);
                if (start >= last) break;
                const auto end = when(base + h.tick + h.duration);
                if (end <= frame || chanceRoll(h.group, pass) >= h.chance) continue;
                const float gain = h.velocity / 127.f;
                const float l = gain * (1 - std::max(0, h.pan) / 100.f);
                const float r = gain * (1 + std::min(0, h.pan) / 100.f);
                for (auto f = std::max(start, frame); f < std::min(end, last); ++f) {
                    const auto s = voiceSample(h.voice, h.hz, f-start, end-f-1, rate);
                    out[2*(f-frame)] += s*l;
                    out[2*(f-frame)+1] += s*r;
                }
            }
        }
    }
};

// The producer owns back, the callback owns front. Only the middle slot changes owners.
// A release/acquire exchange publishes complete vectors and recycles them off the audio thread.
class RackPlayer {
    static_assert(std::atomic<int>::is_always_lock_free);
    std::array<RackSequence,3> slots;
    std::atomic<int> middle{1};
    int front = 0, back = 2;
    static constexpr int dirty = 4;
public:
    void publish(RackSequence sequence) {
        slots[back] = std::move(sequence);
        back = middle.exchange(back | dirty, std::memory_order_acq_rel) & ~dirty;
    }
    void render(float* out, int count, int64_t frame, int rate, int bpm,const TempoMap* map=nullptr) noexcept {
        if (middle.load(std::memory_order_acquire) & dirty)
            front = middle.exchange(front, std::memory_order_acq_rel) & ~dirty;
        slots[front].mix(out, count, frame, rate, bpm,map);
    }
};
}
