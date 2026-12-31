#include "capture.hpp"
#include <cassert>
#include <vector>

int main() {
    pocket::CaptureClock clock{96000,24000,48000};
    assert(clock.songFrame(95999)==-1 && clock.chunk(-1,256)==1);
    assert(clock.songFrame(96000)==0 && clock.songFrame(168000)==24000);
    assert(clock.chunk(71900,256)==100);
    pocket::Monitor m;
    m.reset(4095);
    std::array<int16_t,480> dry{};
    std::array<float,960> speaker{};
    dry[0]=8192;
    m.push(dry.data(),480,1,0,50);
    m.add(speaker.data(),480);
    assert(speaker[0]==.125 && speaker[1]==.125);
    m.reset(1<<9);
    // Visual-only tracking on a stereo input must not feed the speaker ring.
    std::array<int16_t,960> stereo{};
    constexpr uint64_t patch=40ULL|100ULL<<8|80ULL<<16|100ULL<<24|1ULL<<32;
    for(int n=0;n<10;++n) {
        for(int i=0;i<480;++i)
            stereo[2*i]=stereo[2*i+1]=int16_t(std::sin(pocket::fx::tau*432*(480*n+i)/48000)*16384);
        auto original=stereo;
        m.push(stereo.data(),480,2,patch,0);
        assert(original==stereo && m.head.load()==0);
    }
    assert(std::abs(m.tune.detectedHz()-432)<2);
    stereo.fill(0);
    for(int i=0;i<5;++i) m.push(stereo.data(),480,2,patch,0);
    assert(m.tune.detectedHz()==0);
    m.reset(1<<9);
    std::vector<float> result;
    for(int n=0;n<100;++n) {
        for(int i=0;i<480;++i)
            dry[i]=int16_t(std::sin(pocket::fx::tau*432*(480*n+i)/48000)*16384);
        auto before=dry;
        m.push(dry.data(),480,1,40ULL|100ULL<<8|80ULL<<16|100ULL<<24|1ULL<<32,100);
        assert(before==dry);
        if(n>60) assert(std::abs(m.tune.detectedHz()-432)<2);
        speaker.fill(0);
        m.add(speaker.data(),480);
        for(int i=0;i<480;++i) result.push_back(speaker[i*2]);
    }
    int crossings=0;
    for(int i=24000;i<48000;++i) crossings+=result[i-1]<0 && result[i]>=0;
    assert(std::abs(crossings*2-440)<=4);
}
