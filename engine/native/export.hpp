#pragma once
#include "song.hpp"
#include "mixer.hpp"

namespace pocket {
// A worker owns this graph. It never borrows the live console, transport or monitor.
struct ExportGraph {
    Song song;
    mix::Mixer mixer;
    RackSequence rack;
    std::array<uint64_t,8> settings{};
    std::array<fx::Processor,8> effects;
    int rate=48000,bpm=120,source=mix::master;
    bool dry=false;
    int64_t frame=0;
    void prepare(int hz,int tempo,int channel,bool raw) {
        rate=hz; bpm=tempo; source=channel; dry=raw; frame=0;
        song.setup(rate,bpm);
        mixer.automation=&song.automation;
        mixer.stem=source;
        mixer.prepare(rate,bpm);
        for(int j=0;j<8;++j) if(settings[j]) effects[j].prepare(rate,bpm);
    }
    void render(float* dest,int frames,int64_t inputEnd) {
        std::array<float*,64> lanes{};
        for(int i=0;i<song.lanes;++i) lanes[i]=mixer.audio[i].data();
        while(frames>0) {
            int n=std::min(256,frames);
            mixer.clear(n,song.lanes);
            auto* key=mixer.audio[mix::rack].data();
            auto* bus=mixer.audio[mix::master].data();
            if(frame<inputEnd) rack.mix(key,int(std::min<int64_t>(n,inputEnd-frame)),frame,rate,bpm,&song.timeline);
            if(frame<inputEnd) song.mix(nullptr,int(std::min<int64_t>(n,inputEnd-frame)),frame,lanes.data());
            if(!dry) {
                mixer.sum(n,frame,song.lanes);
                if(source==mix::master) {
                    for(int j=0;j<8;++j) if(settings[j]) {
                        auto p=song.automation.channels[mix::master].effect(settings[j],33+3*j);
                        effects[j].process(bus,key,n,frame,p);
                    }
                    mixer.finish(n,frame);
                }
            }
            const auto* block=dry?mixer.audio[source].data():(source==mix::master?bus:mixer.stemAudio.data());
            std::copy_n(block,n*2,dest);
            dest+=2*n;
            frames-=n;
            frame+=n;
        }
    }
};
}
