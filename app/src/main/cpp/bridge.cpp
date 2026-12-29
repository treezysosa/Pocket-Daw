#include <jni.h>
#include "clock.hpp"

extern "C" JNIEXPORT jlong JNICALL
Java_studio_pocket_NativeEngine_frameAtTick(JNIEnv*, jobject, jlong tick, jint bpm, jint rate) {
    return pocket::frameAtTick(tick, bpm, rate);
}
