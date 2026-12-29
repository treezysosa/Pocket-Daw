#include <jni.h>
#include <atomic>
#include <algorithm>
#include <oboe/Oboe.h>
#include "metronome.hpp"

namespace {
// Only the Android main thread opens and closes the stream.
std::atomic<int> callbacks{0};
static_assert(std::atomic<int>::is_always_lock_free);
std::atomic<int> volume{100}, meter{4}, paused{0};
std::atomic<int64_t> position{0};
static_assert(std::atomic<int64_t>::is_always_lock_free);
class Output final : public oboe::AudioStreamDataCallback {
    std::shared_ptr<oboe::AudioStream> stream;
    pocket::Metronome clock{48000, 120};
public:
    oboe::DataCallbackResult onAudioReady(oboe::AudioStream*, void* data, int32_t count) override {
        auto* samples = static_cast<float*>(data);
        if (paused.load()) {
            std::fill_n(samples, count * 2, 0.f);
        } else {
            clock.render(samples, count, volume.load() / 100.f);
            position.store(clock.position());
        }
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

    int info(int field) {
        if (!stream || stream->getState() == oboe::StreamState::Disconnected) return -1;
        if (field == 0) return stream->getBufferSizeInFrames();
        if (field == 1) return stream->getDeviceId();
        auto result = stream->getXRunCount();
        return result ? result.value() : -1;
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
        paused.store(0);
        position.store(0);
        clock = pocket::Metronome(rate, bpm, meter.load());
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

extern "C" JNIEXPORT void JNICALL
Java_studio_pocket_NativeEngine_configure(JNIEnv*, jobject, jint beats, jint level) {
    meter.store(std::clamp(int(beats), 2, 7));
    volume.store(std::clamp(int(level), 0, 100));
}

extern "C" JNIEXPORT void JNICALL
Java_studio_pocket_NativeEngine_pause(JNIEnv*, jobject, jboolean hold) {
    paused.store(hold);
}

extern "C" JNIEXPORT jlong JNICALL
Java_studio_pocket_NativeEngine_position(JNIEnv*, jobject) {
    return position.load();
}

extern "C" JNIEXPORT jint JNICALL
Java_studio_pocket_NativeEngine_info(JNIEnv*, jobject, jint field) {
    return output.info(field);
}
