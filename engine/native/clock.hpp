#pragma once
#include <cmath>
#include <cstdint>

namespace pocket {
constexpr int ppq = 960;
// Convert absolute tick positions so rounding error never accumulates.
inline int64_t frameAtTick(int64_t tick, int bpm, int rate) noexcept {
    if (tick < 0 || bpm <= 0 || rate <= 0) return -1;
    const double frame = double(tick) * rate * 60 / (double(bpm) * ppq);
    return frame >= double(INT64_MAX) ? -1 : std::llround(frame);
}
}

#include <algorithm>
#include <vector>
namespace pocket {
// Breakpoints are built before streaming. Each segment uses a constant rate,
// with fractional frames carried into the next segment to prevent drift.
class TempoMap {
    struct Segment { double tick,frame,framesPerTick; };
    std::vector<Segment> table;
public:
    void start(int rate,int bpm) {
        table.clear();
        table.push_back({0,0,60.*rate/(ppq*bpm)});
    }
    void append(int tick,int bpm,int rate) {
        auto& last=table.back();
        const double speed=60.*rate/(ppq*bpm);
        if(tick==last.tick) last.framesPerTick=speed;
        else if(tick>last.tick && speed!=last.framesPerTick)
            table.push_back({double(tick),last.frame+(tick-last.tick)*last.framesPerTick,speed});
    }
    int64_t frame(double tick) const noexcept {
        const auto end=std::upper_bound(table.begin(),table.end(),tick,
            [](double t,const Segment& s){return t<s.tick;});
        const auto& s=end==table.begin()?table.front():*(end-1);
        return std::llround(s.frame+(tick-s.tick)*s.framesPerTick);
    }
    double tick(int64_t frame) const noexcept {
        const auto end=std::upper_bound(table.begin(),table.end(),double(frame),
            [](double f,const Segment& s){return f<s.frame;});
        const auto& s=end==table.begin()?table.front():*(end-1);
        return s.tick+(frame-s.frame)/s.framesPerTick;
    }
};
}
