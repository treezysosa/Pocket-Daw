#include "clock.hpp"
#include <cassert>
int main() {
    using pocket::frameAtTick;
    assert(frameAtTick(960, 120, 48000) == 24000);
    assert(frameAtTick(960LL * 137 * 60, 137, 44100) == 44100 * 3600);
    assert(frameAtTick(-1, 90, 44100) == -1);
    assert(frameAtTick(960, 0, 44100) == -1);
    assert(frameAtTick(INT64_MAX, 20, 192000) == -1);
}
