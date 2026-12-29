#pragma once
#include "clock.hpp"

namespace pocket {
// One instance per stream or offline render. Tempo is fixed for a take.
class Metronome {
    int rate, bpm, meter;
    float gain = 1.f;
    int64_t frame = 0, next = 0, beat = 0;
    int age = 0;
    double frequency = 0;
public:
    Metronome(int rate, int bpm, int beats = 4) : rate(rate), bpm(bpm), meter(beats) {}
    int64_t position() const { return frame; }
    void render(float* stereo, int count, float target = 1.f) noexcept {
        if (frame == 0) gain = target;
        const int length = rate / 40;
        for (int i = 0; i < count; ++i, ++frame) {
            if (frame == next) {
                frequency = beat % meter == 0 ? 1500 : 1000;
                next = frameAtTick(++beat * ppq, bpm, rate);
                age = 0;
            }
            float value = 0;
            if (age < length) {
                const double env = 1.0 - double(age) / length;
                value = float(0.22 * env * env *
                              std::sin(6.283185307179586 * frequency * age / rate));
                ++age;
            }
            gain += 0.01f * (target - gain);
            value *= gain;
            *stereo++ = value;
            *stereo++ = value;
        }
    }
};
}
