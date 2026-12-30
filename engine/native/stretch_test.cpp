#include "stretch.hpp"
#include <cassert>
#include <iostream>
int main() {
    for(int length:{12000,18000,30000,36000,48000}) {
        std::vector<int16_t> source(24000),out(length);
        source[0]=24000;
        pocket::stretch(source.data(),24000,out.data(),length,48000,1,0,2);
        assert(out.front()==source.front());
    }
    for(int rate:{44100,48000}) for(int mode:{0,1,2}) {
        std::vector<int16_t> pcm(rate*2);
        for(int i=0;i<rate;++i) pcm[2*i]=int16_t(12000*std::sin(6.283185307*220*i/rate));
        for(int pitch:{0,12,-12}) {
            int length=pitch==0?rate*3/2:rate;
            std::vector<int16_t> out(length*2);
            pocket::stretch(pcm.data(),rate,out.data(),length,rate,2,pitch,mode);
            int crossings=0;
            for(int i=length/4;i<length*3/4;++i) {
                if(out[i*2-2]<0 && out[i*2]>=0) ++crossings;
                assert(out[i*2+1]==0);
            }
            double hz=crossings*2.*rate/length;
            std::cerr<<rate<<" mode "<<mode<<" shift "<<pitch<<" Hz "<<hz<<"\n";
            assert(std::abs(hz-220*std::exp2(pitch/12.))<6);
        }
    }
}
