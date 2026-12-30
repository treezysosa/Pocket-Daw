#include "export.hpp"
#include <cassert>
#include <memory>
int main() {
    using namespace pocket;
    auto graph=std::make_unique<ExportGraph>();
    Region r{0,960,0,-2,0,69,10000,0,false,false,false};
    r.velocity=127;
    graph->song.regions.push_back(r);
    graph->mixer.strips[0].word=mix::unity-50;
    graph->mixer.strips[mix::master].word=mix::unity-50;
    auto peak=[&](int source,bool dry) {
        graph->prepare(48000,120,source,dry);
        float out[8192]{};
        graph->render(out,4096,24000);
        return *std::max_element(out,out+8192);
    };
    assert(std::abs(peak(0,true)-.26f)<.001f);
    assert(std::abs(peak(0,false)-.13f)<.001f);
    assert(std::abs(peak(mix::master,false)-.065f)<.001f);
    graph->prepare(48000,120,0,true);
    float limited[8192]{};
    graph->render(limited,4096,513);
    assert(std::all_of(limited+1026,limited+8192,[](float v){return v==0;}));
}
