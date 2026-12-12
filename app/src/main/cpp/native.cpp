// Saída AAudio de baixa latência + ponte JNI.
#include <aaudio/AAudio.h>
#include <jni.h>
#include <time.h>
#include <thread>
#include "engine.h"

using namespace pd;

static Engine engine;
static AAudioStream* stream = nullptr;
static std::mutex streamLock;
static std::atomic<bool> wanted{false};
static int32_t lastXruns = 0;
static Bank* building = nullptr;

static void openStream();

static aaudio_data_callback_result_t onAudio(AAudioStream* s, void*, void* data, int32_t frames) {
    engine.render(static_cast<float*>(data), frames);
    // Aumenta o buffer somente se houver falhas (xruns).
    int32_t xruns = AAudioStream_getXRunCount(s);
    if (xruns > lastXruns) {
        lastXruns = xruns;
        AAudioStream_setBufferSizeInFrames(
            s, AAudioStream_getBufferSizeInFrames(s) + AAudioStream_getFramesPerBurst(s));
    }
    return AAUDIO_CALLBACK_RESULT_CONTINUE;
}

static void onError(AAudioStream*, void*, aaudio_result_t) {
    // Fone conectado/desconectado: reabre fora do callback.
    std::thread([] {
        std::lock_guard<std::mutex> l(streamLock);
        if (stream) { AAudioStream_close(stream); stream = nullptr; }
        if (wanted) openStream();
    }).detach();
}

static void openStream() {
    AAudioStreamBuilder* b = nullptr;
    if (AAudio_createStreamBuilder(&b) != AAUDIO_OK) return;
    AAudioStreamBuilder_setPerformanceMode(b, AAUDIO_PERFORMANCE_MODE_LOW_LATENCY);
    AAudioStreamBuilder_setSharingMode(b, AAUDIO_SHARING_MODE_EXCLUSIVE);
    AAudioStreamBuilder_setFormat(b, AAUDIO_FORMAT_PCM_FLOAT);
    AAudioStreamBuilder_setChannelCount(b, 2);
    AAudioStreamBuilder_setDataCallback(b, onAudio, nullptr);
    AAudioStreamBuilder_setErrorCallback(b, onError, nullptr);
    if (AAudioStreamBuilder_openStream(b, &stream) == AAUDIO_OK) {
        engine.setSampleRate(AAudioStream_getSampleRate(stream));
        AAudioStream_setBufferSizeInFrames(stream, 2 * AAudioStream_getFramesPerBurst(stream));
        lastXruns = 0;
        AAudioStream_requestStart(stream);
    } else {
        stream = nullptr;
    }
    AAudioStreamBuilder_delete(b);
}

static int latencyFrames() {
    std::lock_guard<std::mutex> l(streamLock);
    if (!stream) return 0;
    int64_t pos = 0, ns = 0;
    if (AAudioStream_getTimestamp(stream, CLOCK_MONOTONIC, &pos, &ns) != AAUDIO_OK) return 0;
    timespec t{};
    clock_gettime(CLOCK_MONOTONIC, &t);
    int64_t now = int64_t(t.tv_sec) * 1000000000 + t.tv_nsec;
    int rate = AAudioStream_getSampleRate(stream);
    int64_t heard = pos + (now - ns) * rate / 1000000000;
    int64_t lat = AAudioStream_getFramesWritten(stream) - heard;
    return int(std::max<int64_t>(0, std::min<int64_t>(lat, rate / 2)));
}

static std::vector<int16_t> shorts(JNIEnv* env, jshortArray a) {
    std::vector<int16_t> v(env->GetArrayLength(a));
    env->GetShortArrayRegion(a, 0, jsize(v.size()), v.data());
    return v;
}

#define JNI(ret, name) extern "C" JNIEXPORT ret JNICALL Java_com_prodrums_mobile_Engine_##name

JNI(void, start)(JNIEnv*, jclass) {
    std::lock_guard<std::mutex> l(streamLock);
    wanted = true;
    if (!stream) openStream();
}
JNI(void, shutdown)(JNIEnv*, jclass) {
    std::lock_guard<std::mutex> l(streamLock);
    wanted = false;
    if (stream) { AAudioStream_requestStop(stream); AAudioStream_close(stream); stream = nullptr; }
}
JNI(void, trigger)(JNIEnv*, jclass, jint slot, jfloat vel) { engine.trigger(slot, vel); }
JNI(void, choke)(JNIEnv*, jclass, jint slot) { engine.chokeSlot(slot); }

JNI(void, beginBank)(JNIEnv*, jclass) { delete building; building = new Bank(); }
JNI(void, addSample)(JNIEnv* env, jclass, jint slot, jint layer, jshortArray data, jint rate) {
    if (!building || slot < 0 || slot >= kSlots) return;
    auto s = std::make_shared<Sample>();
    s->data = shorts(env, data);
    s->rate = rate;
    auto& layers = building->slot[slot];
    if (int(layers.size()) <= layer) layers.resize(layer + 1);
    layers[layer].push_back(s);
}
JNI(void, commitBank)(JNIEnv*, jclass) { if (building) engine.setBank(building); building = nullptr; }

JNI(void, setPad)(JNIEnv*, jclass, jint slot, jfloat vol, jfloat pan, jfloat tune, jfloat decay) {
    if (slot < 0 || slot >= kSlots) return;
    Params& p = engine.params[slot];
    p.volume = vol; p.pan = pan; p.tune = tune; p.decay = decay;
}
JNI(void, setTone)(JNIEnv*, jclass, jfloat master, jfloat bass, jfloat treble, jfloat drive) {
    engine.master = master; engine.bass = bass; engine.treble = treble; engine.drive = drive;
}
JNI(void, setMetronome)(JNIEnv*, jclass, jboolean on, jfloat bpm, jint beats, jint sub, jfloat vol) {
    engine.bpm = bpm; engine.beatsPerBar = beats; engine.subdivision = sub;
    engine.clickVolume = vol; engine.metronome = on;
}
JNI(void, setSequence)(JNIEnv* env, jclass, jlongArray times, jintArray slots, jfloatArray vels,
                       jlong length, jboolean loop) {
    auto* s = new Sequence();
    jsize n = env->GetArrayLength(times);
    std::vector<jlong> t(n);
    std::vector<jint> sl(n);
    std::vector<jfloat> v(n);
    env->GetLongArrayRegion(times, 0, n, t.data());
    env->GetIntArrayRegion(slots, 0, n, sl.data());
    env->GetFloatArrayRegion(vels, 0, n, v.data());
    // Os tempos chegam em quadros de 48 kHz.
    double k = engine.sampleRate() / 48000.0;
    for (jsize i = 0; i < n; ++i) s->events.push_back({int64_t(t[i] * k), sl[i], v[i]});
    s->length = int64_t(length * k);
    s->loop = loop;
    engine.setSequence(s);
}
JNI(void, setBacking)(JNIEnv* env, jclass, jshortArray data, jint rate, jfloat vol) {
    auto* s = new Sample();
    if (data) s->data = shorts(env, data);
    s->rate = rate;
    engine.backingVolume = vol;
    engine.setBacking(s);
}
JNI(void, play)(JNIEnv*, jclass) { engine.play(); }
JNI(void, stop)(JNIEnv*, jclass) { engine.stop(); }
JNI(jboolean, isPlaying)(JNIEnv*, jclass) { return engine.playing.load(); }
JNI(void, record)(JNIEnv*, jclass, jboolean on) {
    if (on) { engine.latencyFrames = latencyFrames(); engine.startRecording(); }
    else engine.stopRecording();
}
JNI(jlong, recordedLength)(JNIEnv*, jclass) {
    return jlong(engine.recordedLength() * 48000.0 / engine.sampleRate());
}
// Trincas [tempo em 48 kHz, slot, velocidade x 1000].
JNI(jlongArray, recorded)(JNIEnv* env, jclass) {
    auto ev = engine.recorded();
    std::vector<jlong> out;
    for (auto& e : ev) {
        out.push_back(jlong(e.time * 48000.0 / engine.sampleRate()));
        out.push_back(e.slot);
        out.push_back(jlong(e.vel * 1000));
    }
    jlongArray a = env->NewLongArray(jsize(out.size()));
    env->SetLongArrayRegion(a, 0, jsize(out.size()), out.data());
    return a;
}
JNI(jfloat, takePeak)(JNIEnv*, jclass) { return engine.peak.exchange(0); }
JNI(jint, activeVoices)(JNIEnv*, jclass) { return engine.activeVoices.load(); }
JNI(jfloat, latencyMs)(JNIEnv*, jclass) { return latencyFrames() * 1000.f / engine.sampleRate(); }
