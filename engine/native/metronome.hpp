#pragma once
#include "clock.hpp"

namespace pocket {
// One instance per stream or offline render.
class Metronome {
    int rate, bpm, meter;
    float gain = 1.f;
    bool initial = true;
    int64_t frame = 0, next = 0, beat = 0;
    int64_t lead=0,leadBeats=0,punchBeats=0,loopBeats=0,loopFrames=0;
    int age = 0;
    double frequency = 0;
public:
    Metronome(int rate, int bpm, int beats = 4) : rate(rate), bpm(bpm), meter(beats) {}
    void captureTiming(const TempoMap& map,int64_t countIn,int64_t punch,int64_t length) {
        lead=countIn;
        leadBeats=std::llround(double(lead)*bpm/(60.*rate));
        punchBeats=std::llround(map.tick(punch)/ppq);
        loopBeats=std::llround(map.tick(punch+length)/ppq)-punchBeats;
        loopFrames=length;
    }
private:
    int64_t loopStart=0, loopEnd=0;
    void seek(const TempoMap& map,int64_t tick) noexcept {
        frame=map.frame(tick);
        beat=(tick+ppq-1)/ppq;
        next=map.frame(beat*ppq);
        age=rate/40;
    }
public:
    void setWindow(const TempoMap& map,int64_t start,int64_t end) noexcept {
        loopStart=start;
        loopEnd=end ? map.frame(end) : 0;
        seek(map,start);
    }
    int chunk(int count) const noexcept {
        return loopEnd && frame+count>loopEnd ? int(loopEnd-frame) : count;
    }
    void wrap(const TempoMap& map) noexcept {
        if(loopEnd && frame==loopEnd) seek(map,loopStart);
    }
    int64_t position() const { return frame; }
    void render(float* stereo, int count, float target = 1.f,const TempoMap* map=nullptr) noexcept {
        if (initial) { gain = target; initial = false; }
        const int length = rate / 40;
        for (int i = 0; i < count; ++i, ++frame) {
            if (frame == next) {
                frequency = beat % meter == 0 ? 1500 : 1000;
                ++beat;
                if(!map || beat<=leadBeats) next=frameAtTick(beat*ppq,bpm,rate);
                else {
                    const auto b=beat-leadBeats;
                    const auto pass=loopBeats>0 && b>punchBeats?(b-punchBeats)/loopBeats:0;
                    next=lead+pass*loopFrames+map->frame((b-pass*loopBeats)*ppq);
                }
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
