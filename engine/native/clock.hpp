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
