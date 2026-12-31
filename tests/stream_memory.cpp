// Measure the PCM buffers only. Run each strategy in a separate Linux process.
#include "pcm_stream.hpp"
#include <cassert>
#include <cstdio>
#include <cstring>
#include <sys/resource.h>

int main(int argc,char** argv) {
    assert(argc==3);
    constexpr int bytes=48*1024*1024;
    auto report=[](size_t allocated) {
        rusage usage{};
        assert(getrusage(RUSAGE_SELF,&usage)==0);
        std::printf("PCM storage %zu bytes, process peak RSS %ld KiB\n",allocated,usage.ru_maxrss);
    };
    if(std::strcmp(argv[2],"resident")==0) {
        FILE* f=std::fopen(argv[1],"rb");
        assert(f);
        std::vector<int16_t> pcm(bytes/2);
        assert(std::fread(pcm.data(),1,bytes,f)==bytes);
        std::fclose(f);
        report(pcm.capacity()*sizeof(int16_t));
    } else {
        pocket::PcmStream reader(argv[1],0,bytes,2,false,false,false);
        assert(reader.prime());
        for(int frame=0;frame<bytes/4;frame+=256) {
            reader.refill();
            auto data=reader.at(frame,0);
            assert(data && data[0]==0);
        }
        assert(!reader.error() && !reader.latePages());
        report(reader.memory());
    }
}
