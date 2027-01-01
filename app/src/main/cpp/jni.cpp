// The bridge between Kotlin and the engine, plus the AAudio output.
#include "engine.h"
#include <aaudio/AAudio.h>
#include <android/log.h>
#include <jni.h>
#include <time.h>

namespace {
struct Out {
    Engine* e = nullptr; AAudioStream* s = nullptr; std::atomic<bool> lost{false}; std::atomic<float> load{0}; int32_t under = 0; int burst = 0;
    static aaudio_data_callback_result_t data(AAudioStream* s, void* u, void* buf, int32_t n) {
        auto* o = (Out*)u; timespec a, b; clock_gettime(CLOCK_MONOTONIC, &a); o->e->render((float*)buf, n); clock_gettime(CLOCK_MONOTONIC, &b);
        float l = (float)((double)(b.tv_sec - a.tv_sec) + (double)(b.tv_nsec - a.tv_nsec) * 1e-9) * SR / (float)n; o->load = o->load + (l - o->load) * .05f;
        int32_t x = AAudioStream_getXRunCount(s); if (x > o->under) { o->under = x; int32_t z = AAudioStream_getBufferSizeInFrames(s); if (z < o->burst * 8) AAudioStream_setBufferSizeInFrames(s, z + o->burst); } // give it room only when it is needed
        return AAUDIO_CALLBACK_RESULT_CONTINUE;
    }
    static void error(AAudioStream*, void* u, aaudio_result_t) { ((Out*)u)->lost = true; }
    bool open() {
        close(); AAudioStreamBuilder* b; if (AAudio_createStreamBuilder(&b) != AAUDIO_OK) return false;
        AAudioStreamBuilder_setFormat(b, AAUDIO_FORMAT_PCM_FLOAT); AAudioStreamBuilder_setChannelCount(b, 2); AAudioStreamBuilder_setSampleRate(b, SR); AAudioStreamBuilder_setPerformanceMode(b, AAUDIO_PERFORMANCE_MODE_LOW_LATENCY);
        AAudioStreamBuilder_setSharingMode(b, AAUDIO_SHARING_MODE_EXCLUSIVE); AAudioStreamBuilder_setUsage(b, AAUDIO_USAGE_MEDIA); AAudioStreamBuilder_setContentType(b, AAUDIO_CONTENT_TYPE_MUSIC); AAudioStreamBuilder_setDataCallback(b, data, this); AAudioStreamBuilder_setErrorCallback(b, error, this);
        aaudio_result_t r = AAudioStreamBuilder_openStream(b, &s); AAudioStreamBuilder_delete(b); if (r != AAUDIO_OK) { s = nullptr; __android_log_print(ANDROID_LOG_ERROR, "SoundPad", "audio: %s", AAudio_convertResultToText(r)); return false; }
        burst = AAudioStream_getFramesPerBurst(s); AAudioStream_setBufferSizeInFrames(s, burst * 2); under = 0; lost = false; return AAudioStream_requestStart(s) == AAUDIO_OK;
    }
    void close() { if (s) { AAudioStream_requestStop(s); AAudioStream_close(s); s = nullptr; } }
} out;
Engine* E(jlong h) { return (Engine*)h; }
bool okTrack(int t) { return t >= 0 && t < TRACKS; }
}

#define FN(r, name) extern "C" JNIEXPORT r JNICALL Java_app_soundpad_Native_##name
FN(jlong, create)(JNIEnv*, jobject) { return (jlong) new Engine(); }
FN(void, destroy)(JNIEnv*, jobject, jlong h) { if (out.e == E(h)) { out.close(); out.e = nullptr; } delete E(h); }
FN(jboolean, start)(JNIEnv*, jobject, jlong h) { out.e = E(h); return out.open(); }
FN(void, stop)(JNIEnv*, jobject) { out.close(); }
FN(jboolean, lost)(JNIEnv*, jobject) { return out.lost.load(); }
FN(void, set)(JNIEnv*, jobject, jlong h, jint b, jint id, jfloat v, jboolean hand) { E(h)->set(b, id, v, hand); }
FN(void, setAll)(JNIEnv* j, jobject, jlong h, jint b, jfloatArray a) { jsize n = j->GetArrayLength(a); std::vector<float> v((size_t)n); j->GetFloatArrayRegion(a, 0, n, v.data()); for (int i = 0; i < n; i++) E(h)->set(b, i, v[(size_t)i], false); }
FN(void, cmd)(JNIEnv*, jobject, jlong h, jint type, jint t, jint a, jfloat v) { if (okTrack(t) && !(type == C_LAUNCH && a >= SCENES)) E(h)->send({type, t, a, v}); }
FN(void, flags)(JNIEnv*, jobject, jlong h, jfloat bpm, jfloat swing, jboolean song, jboolean metro, jboolean rec, jint quant) { auto* e = E(h); e->bpm = bpm; e->swing = swing; e->songMode = song; e->metro = metro; e->rec = rec; e->quant = quant; }
FN(void, tapeStop)(JNIEnv*, jobject, jlong h, jboolean on) { E(h)->tapeStop = on; }
FN(void, stem)(JNIEnv*, jobject, jlong h, jint t) { E(h)->stem = t; }
FN(void, scopeOf)(JNIEnv*, jobject, jlong h, jint b) { E(h)->scopeTrack = b; }
/** Notes as (start, length, pitch, velocity 0..127); automation as lanes of [steps] values each. */
FN(void, clip)(JNIEnv* j, jobject, jlong h, jint t, jint s, jint len, jintArray notes, jintArray laneIds, jfloatArray laneV) {
    if (!okTrack(t) || s < 0 || s >= SCENES) return; if (len <= 0) { E(h)->putClip(t, s, nullptr); return; }
    auto* c = new Clip(); c->len = len; jsize n = j->GetArrayLength(notes); std::vector<jint> v((size_t)n); j->GetIntArrayRegion(notes, 0, n, v.data()); for (size_t i = 0; i + 3 < v.size(); i += 4) c->notes.push_back({v[i], v[i + 1], v[i + 2], (float)v[i + 3] / 127.f});
    jsize m = j->GetArrayLength(laneIds), q = j->GetArrayLength(laneV); if (m) { std::vector<jint> ids((size_t)m); std::vector<float> f((size_t)q); j->GetIntArrayRegion(laneIds, 0, m, ids.data()); j->GetFloatArrayRegion(laneV, 0, q, f.data()); long k = q / m; for (long i = 0; i < m; i++) c->lanes.push_back({ids[(size_t)i], std::vector<float>(f.begin() + i * k, f.begin() + (i + 1) * k)}); }
    E(h)->putClip(t, s, c);
}
/** Blocks as (track, start, length, clip, offset), all times in ticks. */
FN(void, song)(JNIEnv* j, jobject, jlong h, jintArray blocks, jint end, jboolean loop, jint a, jint b) {
    auto* s = new Song(); s->end = end; s->loop = loop; s->loopA = a; s->loopB = b; jsize n = j->GetArrayLength(blocks); std::vector<jint> v((size_t)n); j->GetIntArrayRegion(blocks, 0, n, v.data());
    for (size_t i = 0; i + 4 < v.size(); i += 5) if (okTrack(v[i]) && v[i + 3] >= 0 && v[i + 3] < SCENES) s->b[v[i]].push_back({v[i + 1], v[i + 2], v[i + 3], v[i + 4]}); E(h)->putSong(s);
}
FN(void, sample)(JNIEnv* j, jobject, jlong h, jint t, jint pad, jfloatArray l, jfloatArray r, jint rate) {
    if (!okTrack(t) || pad < 0 || pad >= PADS) return; if (!l) { E(h)->putSample(t, pad, nullptr); return; }
    auto* s = new Sample(); jsize n = std::min(j->GetArrayLength(l), j->GetArrayLength(r)); s->l.resize((size_t)n + 1); s->r.resize((size_t)n + 1); j->GetFloatArrayRegion(l, 0, n, s->l.data()); j->GetFloatArrayRegion(r, 0, n, s->r.data()); s->rate = (float)rate / SR; E(h)->putSample(t, pad, s);
}
FN(void, render)(JNIEnv* j, jobject, jlong h, jfloatArray o, jint frames) { static thread_local std::vector<float> b; b.resize((size_t)frames * 2); E(h)->render(b.data(), frames); j->SetFloatArrayRegion(o, 0, frames * 2, b.data()); }
/** Everything the screen shows that moves: see Live in Native.kt for the order. */
FN(void, state)(JNIEnv* j, jobject, jlong h, jint t, jfloatArray o) {
    auto* e = E(h); float f[128] = {}; int k = 0; f[k++] = (float)e->uiPos; f[k++] = e->uiPlaying; f[k++] = out.load; f[k++] = (float)out.under; f[k++] = e->reduction; f[k++] = (float)e->voices();
    for (int i = 0; i < TRACKS; i++) { f[k++] = (float)e->uiSlot[i]; f[k++] = (float)e->uiQueued[i]; f[k++] = e->uiClip[i]; } for (int b = 0; b < BUSES; b++) { f[k++] = e->peak[b][0]; f[k++] = e->peak[b][1]; }
    int tt = std::clamp((int)t, 0, TRACKS - 1); for (int i = 0; i < PADS; i++) f[k++] = e->flash(tt, i); for (int s = 0; s < SLOTS; s++) f[k++] = e->fxMeter[std::clamp((int)t, 0, BUSES - 1)][s]; f[k++] = e->env(tt); j->SetFloatArrayRegion(o, 0, std::min((int)j->GetArrayLength(o), k), f);
}
FN(void, values)(JNIEnv* j, jobject, jlong h, jint b, jfloatArray v, jbooleanArray a) { float f[NP]; jboolean q[NP]; for (int i = 0; i < NP; i++) { f[i] = E(h)->value(b, i); q[i] = E(h)->automated(b, i); } j->SetFloatArrayRegion(v, 0, NP, f); j->SetBooleanArrayRegion(a, 0, NP, q); }
FN(void, scope)(JNIEnv* j, jobject, jlong h, jfloatArray o) { auto* e = E(h); float f[1024]; uint32_t w = e->scopeW - 1024; for (uint32_t i = 0; i < 1024; i++) f[i] = e->scope[(w + i) & 2047]; j->SetFloatArrayRegion(o, 0, 1024, f); }
FN(jboolean, taken)(JNIEnv* j, jobject, jlong h, jintArray o) { Taken t; if (!E(h)->taken.pop(t)) return false; jint v[6] = {t.track, t.slot, t.start, t.len, t.pitch, (jint)lrintf(t.vel * 127)}; j->SetIntArrayRegion(o, 0, 6, v); return true; }
FN(void, wave)(JNIEnv* j, jobject, jint table, jfloat at, jfloatArray o) {
    jsize n = j->GetArrayLength(o); std::vector<float> f((size_t)n); auto& W = Wavetables::get(); float p = clampf(at, 0, 1) * (Wavetables::FRAMES - 1.001f); int i = (int)p; float q = p - (float)i; int tb = std::clamp((int)table, 0, Wavetables::TABLES - 1); const float *a = W.wave(tb, i, 1), *b = W.wave(tb, i + 1, 1);
    for (jsize k = 0; k < n; k++) { int x = (int)((long)k * Wavetables::LEN / n); f[(size_t)k] = a[x] + (b[x] - a[x]) * q; } j->SetFloatArrayRegion(o, 0, n, f.data());
}
