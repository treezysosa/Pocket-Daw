#pragma once
#include <array>
#include <cmath>
#include <cstdint>
#include <string_view>

namespace pocket::sdk {
inline constexpr int api=1;
enum class Kind { Voice, Insert };
// Host-owned storage, independent for each voice or processor.
struct State { std::array<double,16> memory{}; };
struct Frame {
    double rate, phase, increment;
    float first, second; // 0..1
    float left,right; // dry input for inserts
};
struct Stereo { float left,right; };
using Render=Stereo (*)(State&,const Frame&) noexcept;
struct Module {
    int abi,major,minor;
    Kind kind;
    int slot;
    const char *key,*name,*category;
    Render render;
};
constexpr bool compatible(const Module& m) {
    if(m.abi!=api || m.major!=1 || m.minor<0 || !m.render || !m.key || !m.name || !m.category) return false;
    if(!*m.name || !*m.category || !*m.key) return false;
    if(m.kind==Kind::Voice ? (m.slot<8 || m.slot>127) :
       (m.kind!=Kind::Insert || m.slot<41 || m.slot>255)) return false;
    for(char c:std::string_view(m.key))
        if(!(c>='a' && c<='z') && !(c>='0' && c<='9') && c!='.') return false;
    return true;
}
template<size_t N> constexpr bool valid(const Module (&list)[N]) {
    for(size_t i=0;i<N;++i) {
        if(!compatible(list[i])) return false;
        for(size_t j=0;j<i;++j) {
            if(std::string_view(list[i].key)==list[j].key ||
               (list[i].slot==list[j].slot && list[i].kind==list[j].kind)) return false;
        }
    }
    return true;
}
}
