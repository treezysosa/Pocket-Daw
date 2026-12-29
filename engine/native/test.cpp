#include "metronome.hpp"
#include <vector>
#include <algorithm>
#include <cassert>
int main() {
    using pocket::frameAtTick;
    assert(frameAtTick(960, 120, 48000) == 24000);
    assert(frameAtTick(960LL * 137 * 60, 137, 44100) == 44100 * 3600);
    assert(frameAtTick(-1, 90, 44100) == -1);
    assert(frameAtTick(960, 0, 44100) == -1);
    assert(frameAtTick(INT64_MAX, 20, 192000) == -1);

    for (int rate : {44100, 48000}) {
        std::vector<float> reference(rate * 4);
        pocket::Metronome(rate, 137).render(reference.data(), rate * 2);
        for (int block : {64, 128, 256, 512, 1024}) {
            std::vector<float> output(reference.size());
            pocket::Metronome live(rate, 137);
            for (int i = 0; i < rate * 2; i += block)
                live.render(output.data() + i * 2, std::min(block, rate * 2 - i));
            assert(output == reference);
        }
        for (int i = 0; i < rate * 2; ++i) {
            assert(reference[2*i] == reference[2*i+1]);
            assert(std::abs(reference[2*i]) <= 0.22f);
        }
        for (int beat = 1; beat <= 4; ++beat) {
            int onset = 2 * frameAtTick(beat * 960, 137, rate);
            assert(reference[onset - 2] == 0);
            assert(reference[onset + 2] > 0);
        }
    }

    // In 3/4 the fourth click repeats the first accent exactly.
    std::vector<float> triple(2 * 96000);
    pocket::Metronome click(48000, 120, 3);
    click.render(triple.data(), 96000);
    assert(click.position() == 96000);
    assert(triple[2] != triple[48000 + 2]);
    assert(triple[2] == triple[144000 + 2]);
    click.render(triple.data(), 96000, 0.f);
    assert(std::abs(triple[144000 + 2]) < 1e-6f);
    click.render(triple.data(), 96000, 1.f);
    assert(triple[144000 + 2] > 0.01f);
}
