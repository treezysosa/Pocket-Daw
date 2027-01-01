#include "song.hpp"
#include "metronome.hpp"
#include <vector>
#include <algorithm>
#include <cassert>
int main() {
    {
        pocket::Song song;
        song.tempoLane.points={{0,120,2},{960,60,2}};
        song.regions.push_back({4,4,0,-1,1,69,10000,0,false,false,false});
        song.setup(48000,120);
        assert(song.regions[0].begin==24000 && song.regions[0].end==72000);
        assert(song.timeline.tick(48000)==1440);
        pocket::Metronome loop(48000,120);
        loop.setWindow(song.timeline,240,1440);
        const int length=48000-6000;
        std::vector<float> passes(4*length);
        for(int i=0;i<2*length;) {
            const int n=loop.chunk(std::min(179,2*length-i));
            assert(n>0);
            loop.render(passes.data()+2*i,n,1,&song.timeline);
            loop.wrap(song.timeline);
            i+=n;
        }
        assert(loop.position()==6000 && passes[2]==0 && passes[2*18001]!=0);
        assert(std::equal(passes.begin(),passes.begin()+2*length,passes.begin()+2*length));
        loop.setWindow(song.timeline,1440,0);
        assert(loop.position()==48000 && loop.chunk(257)==257);
        pocket::Metronome muted(48000,120);
        muted.setWindow(song.timeline,960,1440);
        muted.render(passes.data(),128,0,&song.timeline);
        assert(std::all_of(passes.begin(),passes.begin()+256,[](float x){ return x==0; }));
        pocket::Metronome click(48000,120);
        std::vector<float> out(146000);
        click.render(out.data(),73000,1,&song.timeline);
        assert(out[48001*2]==0 && out[72001*2]!=0);
        pocket::Metronome recording(48000,120,2);
        recording.captureTiming(song.timeline,48000,24000,48000);
        out.resize(340000);
        recording.render(out.data(),170000,1,&song.timeline);
        assert(out[48001*2]!=0 && out[72001*2]!=0 && out[120001*2]!=0 && out[168001*2]!=0);
        song.tempoLane.points={{0,120,0},{960,60,0}};
        song.setup(48000,120);
        assert(song.timeline.frame(960)>32000 && song.timeline.frame(960)<34000);
        for(int t=0;t<19200;t+=30)
            assert(std::abs(song.timeline.tick(song.timeline.frame(t))-t)<.03);
    }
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
    pocket::Song song;
    song.waves.push_back({1, 48000, {16384, -8192, 0}});
    song.regions.push_back({1, 1, 0, 0, 0, 0, 10000, -100, false, true, false});
    song.regions.push_back({1, 1, 0, 0, 0, 0, 10000, 100, true, false, false});
    song.regions.push_back({2, 16, 0, -1, 1, 60, 8000, 0, false, false, false});
    song.setup(48000, 120);
    std::vector<float> mix(48000), blocks(48000);
    song.mix(mix.data(), 24000, 0);
    assert(mix[11998] == 0 && mix[12000] == .5f && mix[12001] == 0);
    assert(mix[12005] == .5f && mix[12006] == .5f && mix[12007] == 0);
    assert(mix[24100] != 0 && mix[24100] == mix[24101] && mix[36100] == 0);
    for (int i = 0; i < 24000; i += 127)
        song.mix(blocks.data() + 2*i, std::min(127, 24000 - i), i);
    assert(mix == blocks);
    pocket::Song chord;
    pocket::Region voice{0, 480, 0, -2, 0, 69, 10000, 0, false, false, false};
    voice.tick = 160;
    voice.velocity = 127;
    chord.regions.push_back(voice);
    voice.note = 76;
    voice.velocity = 72;
    chord.regions.push_back(voice);
    chord.setup(48000, 120);
    std::fill(mix.begin(), mix.end(), 0);
    std::fill(blocks.begin(), blocks.end(), 0);
    chord.mix(mix.data(), 24000, 0);
    assert(mix[7998] == 0 && mix[8400] != 0 && mix[32000] == 0);
    for (int i = 0; i < 24000; i += 113)
        chord.mix(blocks.data()+2*i, std::min(113,24000-i), i);
    assert(mix == blocks);
    pocket::RackSequence kit;
    kit.ticks = 720;
    kit.loop = true;
    kit.hits.push_back({0, 240, 1, 36, 127, -100, 100, 0, 65.4});
    kit.hits.push_back({240, 120, 3, 42, 100, 100, 0, 1, 92.5});
    std::fill(mix.begin(), mix.end(), 0);
    std::fill(blocks.begin(), blocks.end(), 0);
    kit.mix(mix.data(), 24000, 0, 44100, 137);
    assert(mix[400] != 0 && mix[401] == 0 && mix[12000] == 0 && mix[12001] == 0);
    pocket::RackPlayer player;
    player.publish(kit);
    for (int i = 0; i < 24000; i += 97)
        player.render(blocks.data()+2*i, std::min(97,24000-i), i, 44100, 137);
    assert(blocks == mix);
    player.publish(kit);
    player.publish({});
    std::fill(blocks.begin(), blocks.end(), 0);
    player.render(blocks.data(), 24000, 0, 44100, 137);
    for (float v : blocks) assert(v == 0.f);
    for (int voice = 1; voice <= 8; ++voice) {
        double energy = 0;
        for (int i = 0; i < 2000; ++i) {
            float v = pocket::voiceSample(voice, 100, i, 1999-i, 48000);
            assert(std::isfinite(v) && std::abs(v) < 1);
            energy += v*v;
        }
        assert(energy > 0);
    }
}
