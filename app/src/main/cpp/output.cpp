#include <jni.h>
#include <atomic>
#include <algorithm>
#include <oboe/Oboe.h>
#include "metronome.hpp"
#include "song.hpp"
#include <fstream>
#include <mutex>

namespace {
// Only the Android main thread opens and closes the stream.
std::atomic<int> callbacks{0}, peak{0};
static_assert(std::atomic<int>::is_always_lock_free);
std::atomic<int> volume{100}, meter{4}, paused{0};
std::atomic<int64_t> position{0};
static_assert(std::atomic<int64_t>::is_always_lock_free);
std::mutex stagingLock;
pocket::Song staging;
pocket::RackPlayer rack;
class Output final : public oboe::AudioStreamDataCallback {
    std::shared_ptr<oboe::AudioStream> stream;
    pocket::Metronome clock{48000, 120};
    pocket::Song song;
    int outputRate = 48000, tempo = 120;
public:
    oboe::DataCallbackResult onAudioReady(oboe::AudioStream*, void* data, int32_t count) override {
        auto* samples = static_cast<float*>(data);
        if (paused.load()) {
            std::fill_n(samples, count * 2, 0.f);
        } else {
            const auto first = clock.position();
            clock.render(samples, count, volume.load() / 100.f);
            rack.render(samples, count, first, outputRate, tempo);
            song.mix(samples, count, first);
            float maximum = 0.f;
            for (int i = 0; i < count * 2; ++i)
                maximum = std::max(maximum, std::abs(samples[i]));
            const int level = int(maximum * 10000);
            if (level > peak.load(std::memory_order_relaxed))
                peak.store(level, std::memory_order_relaxed);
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
        if (field == 3) return peak.load();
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
        outputRate = rate;
        tempo = bpm;
        callbacks.store(0);
        peak.store(0);
        paused.store(0);
        position.store(0);
        clock = pocket::Metronome(rate, bpm, meter.load());
        {
            std::lock_guard<std::mutex> lock(stagingLock);
            song = std::move(staging);
        }
        song.setup(rate, bpm);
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

extern "C" JNIEXPORT void JNICALL
Java_studio_pocket_NativeEngine_clearSong(JNIEnv*, jobject) {
    std::lock_guard<std::mutex> lock(stagingLock);
    staging = {};
    rack.publish({});
}

extern "C" JNIEXPORT jint JNICALL
Java_studio_pocket_NativeEngine_wave(JNIEnv* env, jobject, jstring path, jlong offset,
                                    jint bytes, jint channels, jint rate) {
    if (channels < 1 || channels > 2 || bytes <= 0 || bytes > 67108864 ||
        bytes % (channels * 2) || rate <= 0) return -1;
    const char* name = env->GetStringUTFChars(path, nullptr);
    if (!name) return -1;
    std::ifstream file(name, std::ios::binary);
    env->ReleaseStringUTFChars(path, name);
    if (!file.seekg(offset)) return -1;
    try {
        pocket::Wave wave{channels, rate, std::vector<int16_t>(bytes / 2)};
        if (!file.read(reinterpret_cast<char*>(wave.data.data()), bytes)) return -1;
        std::lock_guard<std::mutex> lock(stagingLock);
        staging.waves.push_back(std::move(wave));
        return jint(staging.waves.size() - 1);
    } catch (const std::bad_alloc&) { return -1; }
}

extern "C" JNIEXPORT void JNICALL
Java_studio_pocket_NativeEngine_clip(JNIEnv*, jobject, jint start, jint length, jint offset,
    jint source, jint steps, jint note, jint gain, jint pan, jboolean reverse, jboolean loop, jboolean fade) {
    std::lock_guard<std::mutex> lock(stagingLock);
    if (source >= int(staging.waves.size())) return;
    staging.regions.push_back({start, length, offset, source, steps, note, gain, pan,
                               bool(reverse), bool(loop), bool(fade)});
}

extern "C" JNIEXPORT void JNICALL
Java_studio_pocket_NativeEngine_tone(JNIEnv*, jobject, jlong tick, jint duration, jint key,
    jint velocity, jint bend, jint modulation, jint pressure, jint gain, jint pan, jboolean fade, jint voice) {
    std::lock_guard<std::mutex> lock(stagingLock);
    pocket::Region tone{0, duration, 0, -2, 0, key, gain, pan, false, false, bool(fade)};
    tone.tick = tick;
    tone.velocity = velocity;
    tone.bend = bend;
    tone.modulation = modulation;
    tone.pressure = pressure;
    tone.voice = voice;
    staging.regions.push_back(tone);
}

extern "C" JNIEXPORT void JNICALL
Java_studio_pocket_NativeEngine_rack(JNIEnv* env, jobject, jintArray data, jint ticks, jboolean loop) {
    const int count = env->GetArrayLength(data);
    if (count % 8 || count > 8 * 32 * 128 * 8 * 8 || ticks < 240 || ticks > 32 * 128 * 240) return;
    pocket::RackSequence sequence;
    sequence.ticks = ticks;
    sequence.loop = loop;
    if (count > 0) {
        sequence.hits.reserve(count / 8);
        auto* values = env->GetIntArrayElements(data, nullptr);
        if (!values) return;
        for (int i = 0; i < count; i += 8) {
            const auto* v = values + i;
            if (v[0] < 0 || v[0] >= ticks || v[1] < 1 || v[1] > 480 || v[1] > ticks - v[0]) continue;
            sequence.hits.push_back({v[0], v[1], v[2], v[3], v[4], v[5], v[6], v[7],
                440 * std::exp2((v[3] - 69.) / 12.)});
        }
        env->ReleaseIntArrayElements(data, values, JNI_ABORT);
        std::sort(sequence.hits.begin(), sequence.hits.end(),
            [](const auto& a, const auto& b) { return a.tick < b.tick; });
    }
    std::lock_guard<std::mutex> lock(stagingLock);
    rack.publish(std::move(sequence));
}

extern "C" JNIEXPORT void JNICALL
Java_studio_pocket_NativeEngine_auditionVoice(JNIEnv* env, jobject, jint voice, jint key,
                                              jint velocity, jshortArray target) {
    const auto size = env->GetArrayLength(target);
    auto* samples = env->GetShortArrayElements(target, nullptr);
    if (!samples) return;
    const double hz = 440 * std::exp2((key - 69.) / 12.);
    for (int i = 0; i < size; ++i) {
        samples[i] = jshort(pocket::voiceSample(voice, hz, i, size-i-1, 48000) * velocity * 200);
    }
    env->ReleaseShortArrayElements(target, samples, 0);
}
