// The polyphonic synth: two oscillators, sub, noise, FM and ring, high-pass plus main filter, two envelopes, two LFOs.
#pragma once
#include "filter.h"
#include "osc.h"

enum Dest { D_OFF, D_PITCH, D_CUT, D_SHAPE_A, D_SHAPE_B, D_LEVEL, D_PAN, D_RES, D_FM, D_COUNT };

struct Lfo {
    double ph = 0; float held = 0, v = 0; Rng r;
    /** [beat] is the song position, used when the LFO is locked to the tempo. */
    float step(int shape, float rate, bool sync, double beat, float bpm) {
        double was = ph;
        if (sync) { int i = iround(rate * (DIVS - 1)); ph = beat / DIV[i]; ph -= floor(ph); } else { ph += lfoHz(rate) * BL / SR; ph -= floor(ph); }
        if (ph < was) held = r.bi(); float t = (float)ph;
        switch (shape) { case 0: return v = fsin(t); case 1: return v = 1 - 4 * fabsf(frac(t + .25f) - .5f); case 2: return v = 1 - 2 * t; case 3: return v = 2 * t - 1; case 4: return v = t < .5f ? 1 : -1; case 5: return v = held; default: v += (held - v) * .004f * (1 + rate * 20); return v; }
    }
};

class Synth {
    struct Voice { Osc a, b; Filter f, hp; Adsr amp, fil; float note = 60, cur = 60, vel = 0, subPh = 0, lev = 0, gl = 0, gr = 0, drift = 0; int key = -1; bool gate = false, cut = false; uint32_t age = 0; };
    static constexpr int NV = 8;
    Voice v[NV]; Rng rng; uint32_t clock = 0; std::vector<std::pair<int, float>> held; float last = 60;
    void start(Voice& o, int key, float vel, int mode, bool slide) {
        bool idle = o.amp.st == Adsr::OFF; o.key = key; o.note = (float)key; o.vel = vel; o.gate = true; o.cut = false; o.age = ++clock; if (!slide && mode != 1) o.cur = last; last = (float)key;
        if (idle) { o.a.start(rng, true); o.b.start(rng, true); o.f.reset(); o.hp.reset(); o.subPh = 0; o.lev = 0; o.fil.v = 0; o.drift = rng.bi(); }
        if (!slide || idle) { o.amp.on(); o.fil.on(); if (!slide) o.fil.v *= .3f; }
    }
public:
    Lfo l1, l2; float env = 0, cutNow = 0; // for the display
    Synth() { held.reserve(32); for (auto& o : v) o.drift = rng.bi(); l2.r.s = 99; }
    bool idle() const { for (auto& o : v) if (o.amp.st != Adsr::OFF) return false; return true; }
    int sounding() const { int n = 0; for (auto& o : v) n += o.amp.st != Adsr::OFF; return n; }
    void noteOn(int key, float vel, const float* t) {
        int mode = iround(t[MODE]);
        if (mode) { // mono retriggers, legato slides while keys overlap
            bool over = !held.empty() && v[0].gate; if (held.size() < 32) held.push_back({key, vel});
            for (int i = 1; i < NV; i++) if (v[i].gate) { v[i].gate = false; v[i].amp.off(); v[i].fil.off(); }
            start(v[0], key, vel, mode, mode == 2 && over); return;
        }
        Voice* b = nullptr; for (auto& o : v) if (o.key == key && o.gate) b = &o;
        if (!b) for (auto& o : v) if (o.amp.st == Adsr::OFF) { b = &o; break; }
        if (!b) for (auto& o : v) if (!o.gate && (!b || o.amp.v < b->amp.v)) b = &o;
        if (!b) for (auto& o : v) if (!b || o.age < b->age) b = &o;
        start(*b, key, vel, 0, false); if (t[GLIDE] < .001f) b->cur = b->note;
    }
    void noteOff(int key, const float* t) {
        if (iround(t[MODE])) {
            for (size_t i = held.size(); i-- > 0;) if (held[i].first == key) { held.erase(held.begin() + (long)i); break; }
            if (v[0].key == key && v[0].gate) { if (!held.empty()) { v[0].key = held.back().first; v[0].note = (float)v[0].key; last = v[0].note; } else { v[0].gate = false; v[0].amp.off(); v[0].fil.off(); } return; }
        }
        for (auto& o : v) if (o.key == key && o.gate) { o.gate = false; o.amp.off(); o.fil.off(); }
    }
    void allOff() { held.clear(); for (auto& o : v) { o.gate = false; o.amp.off(); o.fil.off(); } }
    /** All sound off: notes end at once, however long their release is. */
    void cut() { allOff(); for (auto& o : v) o.cut = true; }

    /** Adds BL frames. [p] are the smoothed values, [t] the exact ones for switches. */
    void render(const float* p, const float* t, double beat, float bpm, float* outL, float* outR) {
        float mod[D_COUNT] = {};
        mod[iround(t[L1_DEST]) % D_COUNT] += l1.step(iround(t[L1_SHAPE]), t[L1_RATE], t[L1_SYNC] > .5f, beat, bpm) * p[L1_DEPTH];
        mod[iround(t[L2_DEST]) % D_COUNT] += l2.step(iround(t[L2_SHAPE]), t[L2_RATE], t[L2_SYNC] > .5f, beat, bpm) * p[L2_DEPTH];
        int ta = iround(t[A_TYPE]), tb = iround(t[B_TYPE]), ft = iround(t[F_TYPE]); float glide = t[GLIDE] < .001f ? 1 : 1 - expf(-BL / (SR * .002f * powf(300.f, t[GLIDE])));
        float fm = clampf(p[FM] + std::max(0.f, mod[D_FM]), 0, 1), lvl = p[GAIN] * p[GAIN] * 1.3f * clampf(1 + mod[D_LEVEL], 0, 2), pan = clampf(mod[D_PAN], -1, 1); env = 0; cutNow = p[CUT] + mod[D_CUT] * .5f;
        for (auto& o : v) {
            if (o.amp.st == Adsr::OFF) continue;
            alignas(16) float al[BL], ar[BL], bl[BL], br[BL], pm[BL], L[BL], R[BL];
            o.cur += (o.note - o.cur) * glide; float e = o.fil.step(p[FIL_A], p[FIL_D], p[FIL_S], p[FIL_R]), a = o.amp.step(p[AMP_A], p[AMP_D], p[AMP_S], o.cut ? 0 : p[AMP_R]);
            float pitch = o.cur + mod[D_PITCH] * mod[D_PITCH] * (mod[D_PITCH] < 0 ? -12 : 12) + p[ENV_PITCH] * fabsf(p[ENV_PITCH]) * e * 36 + o.drift * p[DRIFT] * .25f, w = p[WIDTH];
            float ha = noteHz(pitch + iround(t[A_OCT]) * 12 + iround(t[A_SEMI]) + p[A_FINE] * .5f), hb = noteHz(pitch + iround(t[B_OCT]) * 12 + iround(t[B_SEMI]) + p[B_FINE] * .5f - o.drift * p[DRIFT] * .1f);
            float la = p[A_LEVEL] * p[A_LEVEL], lb = p[B_LEVEL] * p[B_LEVEL], rg = p[RING]; bool useB = lb > 1e-5f || fm > .001f || rg > .001f;
            if (useB) o.b.render(tb, iround(t[B_WT]), p[B_SHAPE] + mod[D_SHAPE_B] * .5f + p[ENV_POS] * e, p[B_SPREAD], w, hb, nullptr, bl, br, BL); else for (int i = 0; i < BL; i++) bl[i] = br[i] = 0;
            if (fm > .001f) for (int i = 0; i < BL; i++) pm[i] = (bl[i] + br[i]) * fm * fm * .9f;
            o.a.render(ta, iround(t[A_WT]), p[A_SHAPE] + mod[D_SHAPE_A] * .5f + p[ENV_POS] * e, p[A_SPREAD], w, ha, fm > .001f ? pm : nullptr, al, ar, BL);
            float sub = p[SUB] * p[SUB] * .9f, ns = p[NOISE] * p[NOISE] * .5f, si = noteHz(pitch - 12) / SR;
            for (int i = 0; i < BL; i++) { o.subPh += si; o.subPh -= floorf(o.subPh); float c = sub * fsin(o.subPh) + ns * rng.bi(); L[i] = al[i] * la + bl[i] * lb + al[i] * bl[i] * rg + c; R[i] = ar[i] * la + br[i] * lb + ar[i] * br[i] * rg + c; }
            constexpr float OCTAVE = .1003433f; // one octave on the cutoff knob
            float key = (o.cur - 60) / 12 * OCTAVE * p[F_KEY], vf = (o.vel - .6f) * p[VEL_FIL], cut = p[CUT] + key + p[F_ENV] * e * (1 + std::max(0.f, vf)) * .75f + vf * .25f + mod[D_CUT] * .5f;
            if (p[HP_CUT] > .002f) o.hp.run(F_HP12, cutHz(p[HP_CUT] * .85f), p[HP_RES], 0, L, R, BL);
            o.f.run(ft, cutHz(cut), p[RES] * .99f + mod[D_RES] * .5f + std::max(0.f, vf) * .12f, p[F_DRIVE], L, R, BL);
            float g = a * (1 - p[VEL_AMP] + p[VEL_AMP] * o.vel) * lvl, d = (g - o.lev) / BL, x = o.lev; o.lev = g;
            float gl = std::min(1.f, 1 - pan), gr = std::min(1.f, 1 + pan), dl = (gl - o.gl) / BL, dr = (gr - o.gr) / BL;
            for (int i = 0; i < BL; i++) { x += d; o.gl += dl; o.gr += dr; outL[i] += L[i] * x * o.gl; outR[i] += R[i] * x * o.gr; }
            env = std::max(env, a);
        }
    }
};
