#include <jni.h>
#include "stretch.hpp"

extern "C" JNIEXPORT jboolean JNICALL
Java_studio_pocket_NativeEngine_stretch(JNIEnv* env,jobject,jshortArray src,jint begin,jint size,
    jshortArray dst,jint offset,jint length,jint rate,jint channels,jint pitch,jint mode) {
    if(channels<1 || channels>2 || begin<0 || offset<0 || size<=0 || length<=0 ||
        size>env->GetArrayLength(src)/channels-begin ||
        length>env->GetArrayLength(dst)/channels-offset) return false;
    try {
        std::vector<jshort> in(size*channels),out(length*channels);
        env->GetShortArrayRegion(src,begin*channels,size*channels,in.data());
        pocket::stretch(in.data(),size,out.data(),length,rate,channels,pitch,mode);
        env->SetShortArrayRegion(dst,offset*channels,length*channels,out.data());
        return true;
    } catch(const std::exception&) { return false; }
}
