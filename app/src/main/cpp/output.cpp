#include <jni.h>
#include <atomic>
#include <oboe/Oboe.h>
#include "metronome.hpp"

namespace {
// Only the Android main thread opens and closes the stream.
std::atomic<int> callbacks{0};
static_assert(std::atomic<int>::is_always_lock_free);
class Output final : public oboe::AudioStreamDataCallback {
    std::shared_ptr<oboe::AudioStream> stream;
    pocket::Metronome clock{48000, 120};
public:
    oboe::DataCallbackResult onAudioReady(oboe::AudioStream*, void* data, int32_t count) override {
        clock.render(static_cast<float*>(data), count);
        callbacks.fetch_add(1, std::memory_order_relaxed);
        return oboe::DataCallbackResult::Continue;
    }

    void close() {
        if (stream) {
            stream->stop();
            stream->close();
            stream.reset();
        }
    }

    int start(int bpm) {
        close();
        if (bpm < 20 || bpm > 400) return 0;
        oboe::AudioStreamBuilder builder;
        builder.setDirection(oboe::Direction::Output)
            ->setPerformanceMode(oboe::PerformanceMode::LowLatency)
            ->setChannelCount(2)
            ->setFormat(oboe::AudioFormat::Float)
            ->setDataCallback(this);
        if (builder.openStream(stream) != oboe::Result::OK) return 0;
        const int rate = stream->getSampleRate();
        callbacks.store(0);
        clock = pocket::Metronome(rate, bpm);
        if (stream->requestStart() == oboe::Result::OK) return rate;
        close();
        return 0;
    }
};
Output output;
}

extern "C" JNIEXPORT jint JNICALL
Java_studio_pocket_NativeEngine_start(JNIEnv*, jobject, jint bpm) {
    return output.start(bpm);
}

extern "C" JNIEXPORT void JNICALL
Java_studio_pocket_NativeEngine_stop(JNIEnv*, jobject) {
    output.close();
}

extern "C" JNIEXPORT jint JNICALL
Java_studio_pocket_NativeEngine_callbackCount(JNIEnv*, jobject) {
    return callbacks.load();
}
