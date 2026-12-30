#pragma once
#include <cmath>
#include <cstdint>
#include <stdexcept>
#include "vendor/signalsmith-stretch.h"

namespace pocket {
// Run only on the editor worker. Fixed seed lets an audition and saved render agree.
inline void stretch(const int16_t* input,int n,int16_t* output,int m,int rate,int channels,int semitones,int mode) {
    if(n<=0 || m<=0 || n>4*m || m>4*n || rate<8000 || rate>192000 ||
       channels<1 || channels>2 || std::abs(semitones)>12 || mode<0 || mode>2)
        throw std::invalid_argument("Invalid stretch range");
    if(n==m && semitones==0) {
        std::copy_n(input,n*channels,output);
        return;
    }
    signalsmith::stretch::SignalsmithStretch<float> processor(13);
    if(mode==2) processor.configure(channels,rate/25,rate/100);
    else processor.presetDefault(channels,float(rate));
    processor.setTransposeSemitones(float(semitones));
    if(mode==1) processor.setFormantFactor(1,true);
    // Pad both ends, including very short slices, to cover the analysis window.
    const int pad=processor.outputSeekLength(float(n)/m)+16;
    const int offset=int(std::lround(double(pad)*m/n));
    std::vector<std::vector<float>> in(channels,std::vector<float>(n+2*pad));
    std::vector<std::vector<float>> out(channels,std::vector<float>(m+2*offset));
    for(int c=0;c<channels;++c)
        for(int i=0;i<n;++i) in[c][pad+i]=input[i*channels+c]/32768.f;
    if(!processor.exact(in,n+2*pad,out,m+2*offset)) throw std::runtime_error("Slice too short");
    // A short overlap restores the dry attack at a drum slice boundary.
    // Only preserve unpitched onsets. Do not mix two pitches on sustained notes.
    const int attack=mode==2 && !semitones ? std::min({n/4,m/4,rate/100}) : 0;
    for(int c=0;c<channels;++c) for(int i=0;i<m;++i) {
        float v=out[c][offset+i];
        if(i<attack) {
            float weight=std::min(1.f,2.f*(attack-i)/attack);
            v+=weight*(input[i*channels+c]/32768.f-v);
        }
        if(!std::isfinite(v)) throw std::runtime_error("Invalid stretch output");
        output[i*channels+c]=int16_t(std::clamp(std::round(v*32768),-32768.f,32767.f));
    }
}
}
