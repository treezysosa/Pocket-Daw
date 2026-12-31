#include "song.hpp"
#include <cassert>
#include <cstdio>
#include <thread>

using namespace pocket;

int main() {
    char path[]="/tmp/pocket-pcm-XXXXXX";
    int fd=mkstemp(path);
    assert(fd>=0);
    constexpr int page=PcmStream::framesPerPage;
    constexpr int frames=page*9+37;
    std::vector<int16_t> pcm(frames*2);
    for(size_t i=0;i<pcm.size();++i) pcm[i]=int16_t((i*7919)%65536-32768);
    assert(lseek(fd,44,SEEK_SET)==44);
    assert(write(fd,pcm.data(),pcm.size()*2)==ssize_t(pcm.size()*2));
    for(int channels:{1,2}) for(bool reverse:{false,true}) for(bool offline:{false,true}) {
        auto reader=std::make_shared<PcmStream>(path,44,frames*channels*2,channels,reverse,true,offline);
        assert(reader->prime() && reader->memory()<=262160);
        Song resident,paged;
        resident.waves.push_back({channels,44100,std::vector<int16_t>(pcm.begin(),pcm.begin()+channels*frames)});
        paged.waves.push_back({channels,44100,{},1,reader});
        Region clip{0,100,0,0,0,60,10000,-15,reverse,true,true};
        resident.regions.push_back(clip);
        paged.regions.push_back(clip);
        resident.setup(48000,120);
        paged.setup(48000,120);
        for(int f=0;f<500000;f+=197) {
            std::array<float,394> a{},b{};
            resident.mix(a.data(),197,f);
            reader->refill();
            paged.mix(b.data(),197,f);
            assert(a==b);
        }
        assert(!reader->latePages() && !paged.streamError());
    }
    PcmStream late(path,44,frames*4,2,false,false,false);
    assert(late.prime());
    assert(!late.at(6*page,0));
    assert(!late.at(6*page+1,0) && late.latePages()==1);
    late.refill();
    assert(late.at(6*page+1,0)[0]==pcm[2*(6*page+1)]);
    // Force the consumer to run ahead of the worker and check every published slot.
    PcmStream shared(path,44,frames*4,2,false,true,false);
    assert(shared.prime());
    std::atomic<bool> done{false};
    std::thread worker([&] { while(!done.load()) shared.refill(); });
    for(int cycle=0;cycle<30;++cycle) for(int i=0;i<frames;i+=43) {
        const auto* data=shared.at(i,cycle);
        if(data) assert(data[0]==pcm[2*i] && data[1]==pcm[2*i+1]);
    }
    done.store(true);
    worker.join();
    PcmStream changed(path,44,frames*4,2,false,false,true);
    assert(changed.prime());
    assert(ftruncate(fd,44)==0);
    assert(!changed.at(0,0) && changed.error());
    PcmStream truncated(path,44,frames*4,2,false,false,false);
    assert(!truncated.prime());
    close(fd);
    unlink(path);
}
