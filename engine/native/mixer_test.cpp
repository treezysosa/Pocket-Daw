#include "mixer.hpp"
#include <cassert>
#include <memory>

using namespace pocket::mix;
static void near(float value,float target) { assert(std::abs(value-target)<.0001f); }
int main() {
    auto model=std::make_unique<Mixer>();
    Mixer& m=*model;
    auto run=[&] {
        m.prepare(48000,120);
        m.clear(256);
        m.audio[0].fill(.4f);
        m.audio[1].fill(.2f);
        m.audio[rack].fill(.1f);
        m.sum(256,0,2);
        m.finish(256,0);
    };
    run();
    near(m.audio[master][0],.7f);
    // Track 1 through group A at half level, independent of the other track and rack.
    m.strips[0].word=unity-(7ULL<<24);
    m.strips[64].word=unity-50;
    run();
    near(m.audio[master][0],.5f);
    assert(m.strips[master].peak.load()==5000);
    m.reset();
    m.strips[0].word=unity-50+(50ULL<<32);
    run();
    near(m.audio[master][0],.6f);
    m.strips[0].word.fetch_or(1ULL<<57);
    run();
    near(m.audio[master][0],.7f);
    m.strips[0].word.fetch_or(1ULL<<56);
    run();
    near(m.audio[master][0],.3f);
    m.reset();
    m.strips[0].word=unity+(100ULL<<8);
    run();
    near(m.audio[master][0],.3f);
    near(m.audio[master][1],.7f);
    m.reset();
    // Eight active limiters only on the first channel.
    for(auto& s:m.strips[0].slots) s=2ULL | 100ULL<<8 | 50ULL<<16 | 100ULL<<24 | 1ULL<<32;
    run();
    near(m.audio[master][0],.37f);
    m.reset();
    m.strips[0].word=unity-(69ULL<<48);
    m.strips[0].slots[0]=10ULL | 100ULL<<8 | 50ULL<<16 | 100ULL<<24 | 1ULL<<32;
    run();
    assert(m.audio[master][510]<.42f && m.audio[master][510]>.3f);
    m.reset();
    m.strips[0].requestedDelay.store(300);
    m.prepare(48000,120);
    for(int i=0;i<2;++i) {
        m.clear(256);
        if(i==0) m.audio[0][0]=.8f;
        m.sum(256,i*256,1);
        m.finish(256,i*256);
        for(int j=0;j<512;++j) near(m.audio[master][j],i==1 && j==88?.8f:0.f);
    }
    m.reset();
    pocket::Automation automation;
    m.automation=&automation;
    const int expected[]={25,16,0,6};
    for(int curve=0;curve<4;++curve) {
        automation.lanes={{0,0,{{0,0,curve},{960,100,0}}}};
        automation.evaluate(240);
        run();
        near(m.audio[master][0],.3f+.004f*expected[curve]);
    }
    automation.evaluate(480,32768+75);
    run();
    near(m.audio[master][0],.6f);
    automation.evaluate(960);
    run();
    near(m.audio[master][0],.7f);
    automation.lanes.push_back({0,1,{{0,-100,0}}});
    automation.evaluate(960);
    run();
    near(m.audio[master][1],.3f);
    m.strips[0].word=unity|(1ULL<<56);
    run();
    near(m.audio[master][0],.3f);
    auto fx=automation.channels[0];
    fx.v[9]=80; fx.v[10]=24; fx.v[11]=30;
    auto settings=fx.effect(1ULL|(16ULL<<48),9);
    assert(settings.amount==80 && settings.tone==24 && settings.wet==30 && !settings.beats);
    // Shrink a session without clearing the retired lane. Its stale samples must
    // never drive a compressor on the remaining track.
    m.reset();
    m.strips[0].word=unity-(69ULL<<48);
    m.strips[0].slots[0]=10ULL | 100ULL<<8 | 50ULL<<16 | 100ULL<<24 | 1ULL<<32;
    run();
    m.prepare(48000,120);
    m.clear(256,1);
    near(m.audio[1][0],.2f);
    m.audio[0].fill(.4f);
    m.sum(256,0,1);
    m.finish(256,0);
    near(m.audio[master][510],.4f);
    m.reset();
    m.prepare(48000,120);
    m.strips[0].word=unity+(50ULL<<8)+(80ULL<<32);
    for(int block=0;block<200;++block) {
        if(block==1) m.strips[0].word=unity;
        m.clear(128,1);
        m.audio[0].fill(.2f);
        m.sum(128,128*block,1);
        m.finish(128,128*block);
        if(block==1) assert(m.strips[0].pan>0 && m.strips[0].sendA>0);
    }
    assert(m.strips[0].pan==0 && m.strips[0].sendA==0);
    near(m.audio[master][0],.2f);
}
