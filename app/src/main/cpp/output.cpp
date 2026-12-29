#include <jni.h>
#include <atomic>
#include <algorithm>
#include <oboe/Oboe.h>
#include "metronome.hpp"
#include "song.hpp"
#include "effects.hpp"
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
thread_local pocket::Song previewStage;
thread_local bool previewMode = false;
pocket::Song transportStage;
pocket::Song& staging() { return previewMode ? previewStage : transportStage; }
pocket::RackPlayer rack;
std::array<std::atomic<uint64_t>,8> settings{};
class Output final : public oboe::AudioStreamDataCallback {
    std::shared_ptr<oboe::AudioStream> stream;
    pocket::Metronome clock{48000, 120};
    pocket::Song song;
    std::array<pocket::fx::Processor,8> inserts;
    int outputRate = 48000, tempo = 120;
public:
    oboe::DataCallbackResult onAudioReady(oboe::AudioStream*, void* data, int32_t count) override {
        auto* samples = static_cast<float*>(data);
        if (paused.load()) {
            std::fill_n(samples, count * 2, 0.f);
        } else {
            const auto first = clock.position();
            clock.render(samples, count, volume.load() / 100.f);
            std::array<float,512> bus{}, key{};
            for(int offset=0;offset<count;offset+=256) {
                const int n=std::min(256,count-offset);
                std::fill_n(bus.data(),2*n,0.f);
                std::fill_n(key.data(),2*n,0.f);
                rack.render(key.data(),n,first+offset,outputRate,tempo);
                song.mix(bus.data(),n,first+offset);
                for(size_t j=0;j<inserts.size();++j) {
                    pocket::fx::Controls p(settings[j].load(std::memory_order_relaxed));
                    inserts[j].process(bus.data(),key.data(),n,first+offset,p);
                }
                for(int i=0;i<2*n;++i) {
                    float& v=samples[2*offset+i];
                    v=std::clamp(v+bus[i]+key[i],-1.f,1.f);
                }
            }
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
            song = std::move(staging());
        }
        song.setup(rate, bpm);
        for(auto& insert:inserts) insert.prepare(rate,bpm);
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
    staging() = {};
    if (!previewMode) {
        rack.publish({});
        for(auto& word:settings) word.store(0);
    }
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
        int peak = 1;
        for (auto x : wave.data) peak = std::max(peak,std::abs(int(x)));
        wave.normal = 32767.f/peak;
        staging().waves.push_back(std::move(wave));
        return jint(staging().waves.size() - 1);
    } catch (const std::bad_alloc&) { return -1; }
}

extern "C" JNIEXPORT void JNICALL
Java_studio_pocket_NativeEngine_clip(JNIEnv*, jobject, jint start, jint length, jint offset,
    jint source, jint steps, jint note, jint gain, jint pan, jboolean reverse, jboolean loop, jboolean fade) {
    std::lock_guard<std::mutex> lock(stagingLock);
    if (source >= int(staging().waves.size())) return;
    staging().regions.push_back({start, length, offset, source, steps, note, gain, pan,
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
    staging().regions.push_back(tone);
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

extern "C" JNIEXPORT void JNICALL
Java_studio_pocket_NativeEngine_instrument(JNIEnv* env, jobject, jlong tick, jintArray values) {
    using namespace pocket::instrument;
    Packet p{};
    if (env->GetArrayLength(values) != Fields) return;
    env->GetIntArrayRegion(values,0,Fields,p.data());
    std::lock_guard<std::mutex> lock(stagingLock);
    if (p[Sample] >= int(staging().waves.size()) || p[Start]<0 || p[Start]>=p[End] ||
        p[End]>10000 || p[Voices]<1 || p[Voices]>7 || p[Program]<0 || p[Program]>127 ||
        p[Key]<0 || p[Key]>127 || p[Kind]<Flux || p[Kind]>Volt) return;
    staging().addInstrument(tick,p);
}

extern "C" JNIEXPORT jint JNICALL
Java_studio_pocket_NativeEngine_builtin(JNIEnv*, jobject) {
    using namespace pocket::instrument;
    pocket::Wave w{1,48000,{}};
    for (int i=0;i<96000;++i) {
        double t = i/48000., x = tau*pitch(60)*t;
        w.data.push_back(int16_t(18000*std::exp(-t)*(std::sin(x)+.5*std::sin(3.01*x)*std::exp(-2*t))));
    }
    std::lock_guard<std::mutex> lock(stagingLock);
    staging().waves.push_back(std::move(w));
    return jint(staging().waves.size()-1);
}

extern "C" JNIEXPORT void JNICALL
Java_studio_pocket_NativeEngine_preview(JNIEnv* env, jobject, jshortArray target) {
    pocket::Song song;
    {
        std::lock_guard<std::mutex> lock(stagingLock);
        song = std::move(staging());
    }
    int size = env->GetArrayLength(target);
    std::vector<float> audio(size);
    song.setup(48000,120);
    song.mix(audio.data(),size/2,0);
    std::vector<jshort> pcm(size);
    for (int i=0;i<size;++i) pcm[i] = jshort(audio[i]*32767);
    env->SetShortArrayRegion(target,0,size,pcm.data());
}

extern "C" JNIEXPORT void JNICALL
Java_studio_pocket_NativeEngine_previewMode(JNIEnv*, jobject, jboolean enabled) {
    previewMode = enabled;
    previewStage = {};
}

extern "C" JNIEXPORT void JNICALL
Java_studio_pocket_NativeEngine_effects(JNIEnv* env, jobject, jlongArray values) {
    if(env->GetArrayLength(values)!=8) return;
    jlong words[8];
    env->GetLongArrayRegion(values,0,8,words);
    for(int i=0;i<8;++i) settings[i].store(uint64_t(words[i]),std::memory_order_relaxed);
}
