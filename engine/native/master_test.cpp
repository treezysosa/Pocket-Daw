#include "master.hpp"
#include <cassert>
#include <memory>
using namespace pocket;
int main() {
    auto t=std::make_unique<MasterTap>();
    float in[512],out[512];
    for(int i=0;i<512;i+=2) { in[i]=1.25f; in[i+1]=-.25f; }
    t->process(in,256,48000,0,nullptr,1);
    assert(t->read(out,512)==512 && out[0]==1.25f && out[1]==-.25f);
    assert(!t->read(out,512));
    t->process(in,256,48000,0,nullptr,17);
    assert(in[0]==1);
    Wave reference{1,24000,{8192,8192}};
    for(int i=0;i<20;++i) t->process(in,256,48000,256*i,&reference,13);
    assert(std::abs(in[510]-.25f)<.0001f && std::abs(in[511]-.25f)<.0001f);
    for(int i=0;i<300;++i) t->process(in,256,48000,0,nullptr,1);
    assert(t->drops>0);
    t->reset();
    assert(!t->drops && !t->read(out,512));
}
