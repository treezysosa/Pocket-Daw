// Compare identical input blocks with two builds. Time mixing only, excluding fixture construction.
#include "mixer.hpp"
#include <chrono>
#include <cstdio>
#include <memory>
#include <vector>
#include <algorithm>
#include <cassert>

using namespace pocket::mix;
using Clock=std::chrono::steady_clock;
int main(int argc,char**) {
    bool dump=argc>1;
    for(int tracks:{3,16,64}) for(int mode:{0,1,2,3,4}) {
        auto mixer=std::make_unique<Mixer>();
        auto& m=*mixer;
        for(int i=0;i<tracks;++i) {
            m.strips[i].word=unity-10;
            if(mode==4) {
                const auto pan=uint64_t((i*37+12)%201);
                const auto width=uint64_t((i*23+65)%201);
                m.strips[i].word=(unity & ~0xffff00ULL) | (pan<<8) | (width<<16);
            }
            if(mode==2 && i%4==0) {
                m.strips[i].word=unity-(7ULL<<24)+(20ULL<<32);
                m.strips[i].slots[0]=10ULL | 100ULL<<8 | 50ULL<<16 | 100ULL<<24 | 1ULL<<32;
            }
        }
        m.prepare(48000,120);
        std::vector<long long> ns;
        Buffer src{};
        for(int i=0;i<stride;++i) src[i]=(i%31-15)*.0005f;
        long long first=0;
        double total=0;
        for(int b=0;b<(dump?120:1400);++b) {
            const int n=dump?1+(b*67)%256:128;
            m.clear(n,tracks);
            for(int i=0;i<tracks;++i) std::copy_n(src.begin(),2*n,m.audio[i].begin());
            if(mode==1) for(int i=0;i<tracks;++i) m.strips[i].word=unity-(b+i)%60;
            if(mode==3) {
                m.strips[0].word=b<20?unity+(44ULL<<8)+(88ULL<<32):unity;
                m.strips[1].word=b<30?unity-(70ULL<<16):unity;
                m.strips[2].word=b%4==0?unity|(1ULL<<56):unity;
            }
            if(mode==2) {
                m.stem=b%tracks;
                m.strips[0].word=unity-(uint64_t(70-b%tracks)<<48)+(b%2?1ULL<<57:0)+(30ULL<<40);
            }
            if(dump && mode==4) {
                m.stem=b%tracks;
                m.strips[0].word=(m.strips[0].word.load() & ~255ULL) | (b%100);
                if(b==60) m.strips[1].word=unity+(25ULL<<40);
            }
            auto t=Clock::now();
            m.sum(n,first,tracks);
            m.finish(n,first);
            auto elapsed=Clock::now()-t;
            if(b>=100) ns.push_back(std::chrono::duration_cast<std::chrono::nanoseconds>(elapsed).count());
            for(int i=0;i<n*2;++i) total+=std::abs(m.audio[master][i]);
            if(dump) {
                std::fwrite(m.audio[master].data(),sizeof(float),2*n,stdout);
                if(mode==2 || mode==4) std::fwrite(m.stemAudio.data(),sizeof(float),2*n,stdout);
                for(auto& s:m.strips) { int peak=s.peak.exchange(0); std::fwrite(&peak,sizeof peak,1,stdout); }
            }
            first+=n;
        }
        assert(total>0);
        if(!dump) {
            std::sort(ns.begin(),ns.end());
            std::printf("%2d %-8s median %7lld ns p95 %7lld ns sum %.6f\n",tracks,
                mode==0?"steady":mode==1?"riding":mode==2?"routed":mode==3?"pan":"stereo",ns[ns.size()/2],ns[ns.size()*95/100],total);
        }
    }
}
