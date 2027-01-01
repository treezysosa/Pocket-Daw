#include <jni.h>
#include <atomic>
#include <chrono>
#include <thread>
#include <system_error>
#include <algorithm>
#include <oboe/Oboe.h>
#include "metronome.hpp"
#include "song.hpp"
#include "mixer.hpp"
#include "capture.hpp"
#include "live.hpp"
#include "master.hpp"
#include "export.hpp"
#include <memory>
#include <fstream>
#include <mutex>

namespace {
// Only the Android main thread opens and closes the stream.
std::atomic<int> rideWord{0};
std::atomic<int> callbacks{0}, peak{0};
static_assert(std::atomic<int>::is_always_lock_free);
std::atomic<int> volume{100}, meter{4}, paused{0};
std::atomic<int64_t> position{0},songTick{0};
static_assert(std::atomic<int64_t>::is_always_lock_free);
std::mutex stagingLock;
thread_local pocket::Song previewStage;
thread_local std::unique_ptr<pocket::ExportGraph> offline;
thread_local bool previewMode = false;
pocket::Song transportStage;
pocket::Song& staging() { return offline ? offline->song : previewMode ? previewStage : transportStage; }
pocket::RackPlayer rack;
std::array<std::atomic<uint64_t>,8> settings{};
pocket::mix::Mixer console;
pocket::MasterTap masterTap;
class Output final : public oboe::AudioStreamDataCallback {
    std::shared_ptr<oboe::AudioStream> stream;
    pocket::Metronome clock{48000, 120};
    pocket::Song song;
    std::thread reader;
    std::atomic<bool> quit{false};
    int streams=0;
    void runReader() {
        quit.store(false);
        reader=std::thread([this] {
            while(!quit.load()) {
                for(const auto& w:song.waves) if(w.stream) w.stream->refill();
                std::this_thread::sleep_for(std::chrono::milliseconds(5));
            }
        });
    }
    std::array<pocket::fx::Processor,8> inserts;
    pocket::CaptureClock capture;
    bool recording=false;
    std::atomic<int> loadPermille{0}, missed{0};
    float smoothedLoad=0;
    int outputRate = 48000, tempo = 120;
public:
    ~Output() { close(); }
    pocket::Monitor monitor;
    pocket::Live live;
    oboe::DataCallbackResult onAudioReady(oboe::AudioStream*, void* data, int32_t count) override {
        const auto begin=std::chrono::steady_clock::now();
        auto* samples = static_cast<float*>(data);
        if (paused.load()) {
            std::fill_n(samples, count * 2, 0.f);
        } else {
            const float click=volume.load()/100.f;
            std::array<float*,64> lanes{};
            for(int i=0;i<song.lanes;++i) lanes[i]=console.audio[i].data();
            auto& bus=console.audio[pocket::mix::master];
            auto& key=console.audio[pocket::mix::rack];
            for(int offset=0;offset<count;) {
                const auto local=capture.songFrame(clock.position());
                const int n=capture.chunk(local,clock.chunk(std::min(256,count-offset)));
                clock.render(samples+2*offset,n,click,&song.timeline);
                clock.wrap(song.timeline);
                if(local<0) { offset+=n; continue; }
                console.clear(n,song.lanes);
                rack.render(key.data(),n,local,outputRate,tempo,&song.timeline);
                song.mix(nullptr,n,local,lanes.data(),rideWord.load());
                console.sum(n,local,song.lanes);
                for(size_t j=0;j<inserts.size();++j) {
                    auto p=song.automation.channels[pocket::mix::master].effect(settings[j].load(),33+3*j);
                    inserts[j].process(bus.data(),key.data(),n,local,p);
                }
                live.render(bus.data(),n,song.waves);
                const int mode=masterTap.flags.load();
                console.bypassMaster=mode&2;
                console.finish(n,local);
                const auto* ref=song.reference>=0?&song.waves[song.reference]:nullptr;
                masterTap.process(bus.data(),n,outputRate,local,ref,mode);
                for(int i=0;i<2*n;++i) {
                    float& v=samples[2*offset+i];
                    v=std::clamp(v+bus[i],-1.f,1.f);
                }
                offset+=n;
            }
            if(recording) monitor.add(samples,count);
            float maximum = 0.f;
            for (int i = 0; i < count * 2; ++i)
                maximum = std::max(maximum, std::abs(samples[i]));
            const int level = int(maximum * 10000);
            if (level > peak.load(std::memory_order_relaxed))
                peak.store(level, std::memory_order_relaxed);
            position.store(clock.position());
            songTick.store(std::llround(song.timeline.tick(clock.position())));
        }
        if(count>0) {
            const auto elapsed=std::chrono::steady_clock::now()-begin;
            const double fraction=std::chrono::duration<double>(elapsed).count()*outputRate/count;
            if(fraction>1.) missed.fetch_add(1,std::memory_order_relaxed);
            // Time relative to this block's nominal duration, including preemption.
            smoothedLoad+=std::min(1.f,4.f*count/outputRate)*(float(fraction)-smoothedLoad);
            loadPermille.store(int(std::min(100.f,smoothedLoad)*1000.f+.5f),std::memory_order_relaxed);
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
        quit.store(true);
        if(reader.joinable()) reader.join();
        streams=0;
        song.waves.clear();
        song.voices.clear();
        song.regions.clear();
    }

    int resizePlayback(int frames) {
        if(!stream || recording || frames<=0 || frames>stream->getBufferCapacityInFrames()
                || stream->getState()==oboe::StreamState::Disconnected) return -1;
        auto actual=stream->setBufferSizeInFrames(frames);
        return actual?actual.value():-1;
    }

    int info(int field) {
        if (!stream || stream->getState() == oboe::StreamState::Disconnected) return -1;
        if (field == 0) return stream->getBufferSizeInFrames();
        if (field == 3) return peak.load();
        if (field == 1) return stream->getDeviceId();
        if (field == 4) return stream->getFramesPerBurst();
        if (field == 5) return stream->getBufferCapacityInFrames();
        if (field == 6) return loadPermille.load(std::memory_order_relaxed);
        if (field == 7) return missed.load(std::memory_order_relaxed);
        if(field==8) return streams;
        if(field==9 || field==10) {
            int total=0;
            for(const auto& w:song.waves) {
                if(field==9 && w.stream) total+=w.stream->latePages();
                if(field==10) total+=int(w.stream?w.stream->memory():w.data.capacity()*2);
            }
            return total;
        }
        if(field==11) return song.streamError();
        auto result = stream->getXRunCount();
        return result ? result.value() : -1;
    }

    int start(int bpm, pocket::CaptureClock timeline={}, int mask=-1, int64_t startTick=0, int64_t endTick=0) {
        close();
        if (bpm < 20 || bpm > 400) return 0;
        capture=timeline;
        recording=mask>=0;
        oboe::AudioStreamBuilder builder;
        if(recording) {
            monitor.reset(mask);
            builder.setSampleRate(48000)->setSampleRateConversionQuality(oboe::SampleRateConversionQuality::Medium);
        }
        builder.setDirection(oboe::Direction::Output)
            ->setPerformanceMode(oboe::PerformanceMode::LowLatency)
            ->setChannelCount(2)
            ->setFormat(oboe::AudioFormat::Float)
            ->setDataCallback(this);
        if (builder.openStream(stream) != oboe::Result::OK) return 0;
        const int rate = stream->getSampleRate();
        outputRate = rate;
        live.reset(rate);
        masterTap.reset();
        tempo = bpm;
        smoothedLoad=0;
        loadPermille.store(0);
        missed.store(0);
        callbacks.store(0);
        peak.store(0);
        paused.store(0);
        position.store(0);
        songTick.store(0);
        clock = pocket::Metronome(rate, bpm, meter.load());
        {
            std::lock_guard<std::mutex> lock(stagingLock);
            song = std::move(staging());
        }
        rideWord.store(0);
        console.automation=&song.automation;
        try {
            song.setup(rate, bpm);
            if(recording) clock.captureTiming(song.timeline,capture.lead,capture.punch,capture.length);
            else if(startTick || endTick) {
                clock.setWindow(song.timeline,startTick,endTick);
                position.store(clock.position());
                songTick.store(startTick);
            }
            console.prepare(rate,bpm);
            for(auto& insert:inserts) insert.prepare(rate,bpm);
            for(const auto& w:song.waves) if(w.stream) ++streams;
            if(streams) runReader();
        } catch (const std::bad_alloc&) { close(); return 0; }
          catch (const std::system_error&) { close(); return 0; }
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

extern "C" JNIEXPORT jint JNICALL
Java_studio_pocket_NativeEngine_startRange(JNIEnv*,jobject,jint bpm,jint start,jint end) {
    if(start<0 || start>=16000000 || end<0 || end>16000000 || (end && end<=start)) return 0;
    return output.start(bpm,{},-1,start*240LL,end*240LL);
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
Java_studio_pocket_NativeEngine_resizePlayback(JNIEnv*, jobject, jint frames) {
    return output.resizePlayback(frames);
}

extern "C" JNIEXPORT jint JNICALL
Java_studio_pocket_NativeEngine_info(JNIEnv*, jobject, jint field) {
    return output.info(field);
}

extern "C" JNIEXPORT void JNICALL
Java_studio_pocket_NativeEngine_clearSong(JNIEnv*, jobject) {
    std::lock_guard<std::mutex> lock(stagingLock);
    staging() = {};
    if (!previewMode && !offline) {
        rack.publish({});
        console.reset();
        for(auto& word:settings) word.store(0);
    }
}

extern "C" JNIEXPORT jint JNICALL
Java_studio_pocket_NativeEngine_streamWave(JNIEnv* env,jobject,jstring path,jlong offset,
        jint bytes,jint channels,jint rate,jboolean reverse,jboolean loop) {
    if(channels<1 || channels>2 || bytes<=0 || bytes>(128 * 1024 * 1024) || rate<=0) return -1;
    const char* name=env->GetStringUTFChars(path,nullptr);
    if(!name) return -1;
    pocket::Wave wave{channels,rate,{}};
    try {
        wave.stream=std::make_shared<pocket::PcmStream>(name,offset,bytes,channels,
            reverse,loop,previewMode || offline!=nullptr);
    } catch(const std::bad_alloc&) {
        env->ReleaseStringUTFChars(path,name);
        return -1;
    }
    env->ReleaseStringUTFChars(path,name);
    if(!wave.stream->prime()) return -1;
    try {
        std::lock_guard<std::mutex> lock(stagingLock);
        staging().waves.push_back(std::move(wave));
        return jint(staging().waves.size()-1);
    } catch(const std::bad_alloc&) { return -1; }
}

static bool checkRead(JNIEnv* env,const pocket::Song& song) {
    if(!song.streamError()) return true;
    env->ThrowNew(env->FindClass("java/io/IOException"),"Cannot read WAV data. Check project media.");
    return false;
}

extern "C" JNIEXPORT jint JNICALL
Java_studio_pocket_NativeEngine_wave(JNIEnv* env, jobject, jstring path, jlong offset,
                                    jint bytes, jint channels, jint rate) {
    if (channels < 1 || channels > 2 || bytes <= 0 || bytes > (128 * 1024 * 1024) ||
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
    if(offline) offline->rack=std::move(sequence);
    else rack.publish(std::move(sequence));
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
        p[Key]<0 || p[Key]>127 || p[Kind]<Flux || (p[Kind]>Volt && !pocket::sdk::find(pocket::sdk::Kind::Voice,p[Kind]))) return;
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
    for(int i=0;i<8;++i) if(offline) offline->settings[i]=uint64_t(words[i]); else settings[i].store(uint64_t(words[i]),std::memory_order_relaxed);
}

extern "C" JNIEXPORT void JNICALL
Java_studio_pocket_NativeEngine_finishLane(JNIEnv*, jobject, jint id) {
    if(id<0 || id>=64) return;
    std::lock_guard<std::mutex> lock(stagingLock);
    auto& s=staging();
    s.lanes=std::max(s.lanes,id+1);
    while(s.assigned<s.regions.size()) s.regions[s.assigned++].lane=id;
}

extern "C" JNIEXPORT void JNICALL
Java_studio_pocket_NativeEngine_strip(JNIEnv* env,jobject,jint id,jlong word,jint delay,jlongArray slots) {
    if(id<0 || id>=pocket::mix::count || env->GetArrayLength(slots)!=8) return;
    auto& s=(offline?offline->mixer:console).strips[id];
    jlong values[8];
    env->GetLongArrayRegion(slots,0,8,values);
    for(int i=0;i<8;++i) s.slots[i].store(uint64_t(values[i]));
    s.word.store(uint64_t(word));
    s.requestedDelay.store(std::clamp(int(delay),0,4096));
}

extern "C" JNIEXPORT jint JNICALL
Java_studio_pocket_NativeEngine_meter(JNIEnv*,jobject,jint id) {
    return id<0 || id>=pocket::mix::count ? 0 : console.strips[id].peak.exchange(0);
}

// The worker owns previewStage for the entire bounce. No disk or JNI on the callback.
extern "C" JNIEXPORT void JNICALL
Java_studio_pocket_NativeEngine_renderBlock(JNIEnv* env,jobject,jint bpm,jint frame,jshortArray dst) {
    if(!previewMode || env->GetArrayLength(dst)!=4096) return;
    if(!frame) previewStage.setup(48000,bpm);
    std::array<float,4096> data{};
    std::array<jshort,4096> pcm{};
    for(int i=0;i<2048;i+=256) previewStage.mix(data.data()+2*i,256,frame+i);
    if(!checkRead(env,previewStage)) return;
    for(int i=0;i<4096;++i) pcm[i]=jshort(std::lround(data[i]*32767));
    env->SetShortArrayRegion(dst,0,4096,pcm.data());
}

extern "C" JNIEXPORT jint JNICALL
Java_studio_pocket_NativeEngine_recordOutput(JNIEnv*,jobject,jint bpm,jlong lead,jlong punch,jlong length,jint mask) {
    if(lead<0 || punch<0 || length<0) return 0;
    return output.start(bpm,{lead,punch,length},mask);
}

extern "C" JNIEXPORT jfloat JNICALL
Java_studio_pocket_NativeEngine_monitor(JNIEnv* env,jobject,jshortArray pcm,jint count,jint channels,jlong patch,jint level) {
    if(count<1 || count>1024 || count>env->GetArrayLength(pcm) || channels<1 || channels>2) return 0;
    std::array<jshort,1024> input;
    env->GetShortArrayRegion(pcm,0,count,input.data());
    output.monitor.push(input.data(),count/channels,channels,patch,level);
    return patch ? output.monitor.tune.detectedHz() : 0;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_studio_pocket_NativeEngine_live(JNIEnv* env,jobject,jint token,jint group,jintArray values) {
    pocket::instrument::Packet p{};
    if(token>0) {
        if(!values || env->GetArrayLength(values)!=int(p.size())) return false;
        env->GetIntArrayRegion(values,0,int(p.size()),p.data());
    }
    if(token==INT32_MIN) return false;
    return output.live.push(token,group,p);
}

extern "C" JNIEXPORT void JNICALL
Java_studio_pocket_NativeEngine_expression(JNIEnv*,jobject,jint bend,jint mod) {
    output.live.bend.store(std::clamp(int(bend),-8192,8191));
    output.live.mod.store(std::clamp(int(mod),0,127));
}

extern "C" JNIEXPORT void JNICALL
Java_studio_pocket_NativeEngine_automate(JNIEnv* env,jobject,jint channel,jint target,jintArray data) {
    if(channel<0 || channel>=72 || target<0 || target>57 || !data) return;
    const int n=env->GetArrayLength(data);
    if(n%3 || n>4096*3) return;
    std::vector<jint> packet(n);
    env->GetIntArrayRegion(data,0,n,packet.data());
    pocket::Envelope lane{channel,target,{}};
    for(int i=0;i<n;i+=3) lane.points.push_back({packet[i],packet[i+1],packet[i+2]});
    std::lock_guard<std::mutex> lock(stagingLock);
    if(target==57) staging().tempoLane=std::move(lane);
    else staging().automation.lanes.push_back(std::move(lane));
}

extern "C" JNIEXPORT void JNICALL
Java_studio_pocket_NativeEngine_ride(JNIEnv*,jobject,jint channel,jint target,jint value) {
    const bool valid=channel>=0 && channel<72 && target>=0 && target<57 && value>=-1200 && value<=1200;
    rideWord.store(valid?((channel<<22)|(target<<16)|(value+32768)):0);
}

extern "C" JNIEXPORT jlong JNICALL
Java_studio_pocket_NativeEngine_songTick(JNIEnv*,jobject) { return songTick.load(); }

extern "C" JNIEXPORT jlong JNICALL
Java_studio_pocket_NativeEngine_mappedFrame(JNIEnv*,jobject,jlong tick,jint tempo) {
    if(!previewMode || tempo<20 || tempo>400) return -1;
    previewStage.prepareTempo(48000,tempo);
    return previewStage.timeline.frame(tick);
}

extern "C" JNIEXPORT jint JNICALL
Java_studio_pocket_NativeEngine_stepsAt(JNIEnv*,jobject,jlong frame) {
    if(!previewMode || frame<0) return 0;
    return int(std::ceil(previewStage.timeline.tick(frame)/240.));
}

extern "C" JNIEXPORT jobjectArray JNICALL
Java_studio_pocket_NativeEngine_scanModules(JNIEnv* env,jobject) {
    using namespace pocket::sdk;
    auto result=env->NewObjectArray(int(std::size(registry)),env->FindClass("java/lang/String"),nullptr);
    int i=0;
    for(const auto& m:registry) {
        std::string record=std::string(m.key)+"|"+m.name+"|"+m.category+"|"+
            (m.kind==Kind::Voice?"voice":"insert")+"|"+std::to_string(m.slot)+"|"+
            std::to_string(m.abi)+"|"+std::to_string(m.major)+"|"+std::to_string(m.minor)+"|"+
            (probe(m)?"ok":"failed");
        auto entry=env->NewStringUTF(record.c_str());
        env->SetObjectArrayElement(result,i++,entry);
        env->DeleteLocalRef(entry);
    }
    return result;
}

extern "C" JNIEXPORT void JNICALL
Java_studio_pocket_NativeEngine_reference(JNIEnv*,jobject,jint index) {
    std::lock_guard<std::mutex> lock(stagingLock);
    if(index>=0 && index<int(staging().waves.size())) staging().reference=index;
}
extern "C" JNIEXPORT void JNICALL
Java_studio_pocket_NativeEngine_masterMode(JNIEnv*,jobject,jint mode) {
    masterTap.flags.store(mode&31);
}
extern "C" JNIEXPORT jint JNICALL
Java_studio_pocket_NativeEngine_masterRead(JNIEnv* env,jobject,jfloatArray dst) {
    if(!dst) return masterTap.drops.load();
    const int length=env->GetArrayLength(dst);
    auto* data=env->GetFloatArrayElements(dst,nullptr);
    if(!data) return 0;
    const int n=masterTap.read(data,length&~1);
    env->ReleaseFloatArrayElements(dst,data,0);
    return n;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_studio_pocket_NativeEngine_exportGraph(JNIEnv*,jobject,jboolean open) {
    offline.reset();
    if(open) {
        try { offline=std::make_unique<pocket::ExportGraph>(); }
        catch(const std::bad_alloc&) { return false; }
    }
    return true;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_studio_pocket_NativeEngine_exportSetup(JNIEnv*,jobject,jint rate,jint bpm,jint source,jboolean dry) {
    if(!offline || rate<44100 || rate>96000 || bpm<20 || bpm>400 || source<0 ||
       (source>=offline->song.lanes && source!=70 && source!=71) || (dry && source==71)) return false;
    try { offline->prepare(rate,bpm,source,dry); }
    catch(const std::bad_alloc&) { return false; }
    return true;
}

extern "C" JNIEXPORT jlong JNICALL
Java_studio_pocket_NativeEngine_exportFrame(JNIEnv*,jobject,jlong tick) {
    return offline?offline->song.timeline.frame(tick):-1;
}

extern "C" JNIEXPORT void JNICALL
Java_studio_pocket_NativeEngine_exportAudio(JNIEnv* env,jobject,jfloatArray dst,jint frames,jlong rackEnd) {
    if(!offline || frames<=0 || frames>4096 || env->GetArrayLength(dst)<frames*2) return;
    std::array<float,8192> block{};
    offline->render(block.data(),frames,rackEnd);
    if(checkRead(env,offline->song)) env->SetFloatArrayRegion(dst,0,2*frames,block.data());
}
