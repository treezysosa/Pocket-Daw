#include "effects.hpp"
#include <cassert>
#include <set>
#include <iostream>
using namespace pocket::fx;
static void fixtures() {
    constexpr int rate=48000;
    std::vector<float> signal(2*rate),key(signal.size());
    Processor fx;
    auto run=[&](int id,int amount,int tone) {
        fx.prepare(rate,120);
        Controls p(id | uint64_t(amount)<<8 | uint64_t(tone)<<16 | 100ULL<<24 | 1ULL<<32);
        fx.process(signal.data(),key.data(),rate,0,p);
    };
    signal[0]=signal[1]=1;
    run(23,60,30);
    assert(signal[0]==0 && signal[24000]>.99 && signal[48000]>.2);
    std::fill(signal.begin(),signal.end(),.6f);
    std::fill(key.begin()+rate,key.end(),1);
    run(10,100,40);
    assert(signal[rate-2]>.59 && signal.back()<.1);
    // A one-beat ramp takes the limiter from unity to its minimum ceiling.
    std::fill(signal.begin(),signal.end(),.8f);
    fx.prepare(rate,120);
    Controls p(2ULL | 50ULL<<16 | 100ULL<<24 | 1ULL<<32 | 100ULL<<40 | 1ULL<<48);
    fx.process(signal.data(),key.data(),rate,0,p);
    assert(signal[0]==.8f && signal.back()<.071f);
    p.enabled=0;
    std::fill(signal.begin(),signal.end(),.8f);
    fx.process(signal.data(),key.data(),rate,rate,p);
    assert(signal.front()<.1f && signal.back()==.8f);
    for(int id:{39,40}) {
        for(int i=0;i<rate;++i)
            signal[2*i]=signal[2*i+1]=.6f*std::sin(tau*i*(id==39?220:432)/rate);
        run(id,100,80);
        int crossings=0;
        for(int i=rate/2;i<rate;++i)
            if(signal[2*i-2]<0 && signal[2*i]>=0) ++crossings;
        std::cerr<<id<<" frequency "<<crossings*2<<"\n";
        assert(std::abs(2*crossings-440)<=4);
    }
}
int main() {
    fixtures();
    for(int hz:{44100,48000}) {
        std::set<long long> sums;
        for(int id=1;id<=41;++id) {
            Processor fx;
            fx.prepare(hz,120);
            Controls p(id | 75ULL<<8 | 38ULL<<16 | 90ULL<<24);
            double difference=0;
            for(int n=0;n<hz;n+=128) {
                float x[256], dry[256], side[256];
                for(int i=0;i<256;++i) {
                    int t=n+i/2;
                    x[i]=dry[i]=float((t<hz/2?.75:.09)*std::sin(tau*t*(i%2?337:2300)/hz));
                    side[i]=.9f;
                }
                p.enabled=n!=0;
                fx.process(x,side,128,n,p);
                for(int i=0;i<256;++i) {
                    assert(std::isfinite(x[i]));
                    if(!n) assert(x[i]==dry[i]);
                    difference+=std::abs(x[i]-dry[i]);
                }
            }
            if(difference<1) std::cerr<<"unchanged "<<id<<"\n";
            assert(difference>1);
            assert(sums.insert(std::llround(difference*10000)).second);
        }
    }
}
