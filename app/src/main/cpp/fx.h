// Insert effects. Any slot can hold any of them; a slot owns one block of memory that whichever effect is loaded uses.
#pragma once
#include "filter.h"

enum FxType { X_NONE, X_EQ, X_COMP, X_DRIVE, X_CRUSH, X_CHORUS, X_FLANGER, X_PHASER, X_DELAY, X_ECHO, X_REVERB, X_TAPE, X_FILTER, X_PUMP, X_TREM, X_WIDTH, X_COUNT };
struct Clock { double beat; float bpm; bool play; };

/** Stereo delay memory. */
struct Mem {
    static constexpr uint32_t N = 1u << 17, MASK = N - 1;
    std::unique_ptr<float[], void (*)(void*)> l{(float*)calloc(N, 4), free}, r{(float*)calloc(N, 4), free}; uint32_t w = 0;
    void clear() { memset(l.get(), 0, N * 4); memset(r.get(), 0, N * 4); w = 0; }
    void put(float a, float b) { w = (w + 1) & MASK; l[w] = a; r[w] = b; }
    static float at(const float* d, uint32_t w, float back) { float f = floorf(back), x = back - f; uint32_t i = (w - (uint32_t)f) & MASK; return d[i] + (d[(i - 1) & MASK] - d[i]) * x; }
};

/** Tape machine: magnetic saturation with memory, head bump, treble loss, wow, flutter and hiss. */
class Tape {
    float mL = 0, mR = 0, wow = 0, flu = 0, drift = 0, emL = 0, emR = 0, deL = 0, deR = 0, lossL[2] = {}, lossR[2] = {}, drop = 1, dropTo = 1; Biquad bL, bR; int setSpeed = -1; Rng r; Pole dcL, dcR;
public:
    void run(const float* p, int speed, Mem& m, float* L, float* R) {
        static const float BUMP[3] = {55, 85, 120}, TOP[3] = {9000, 15000, 21000}, NOISE_[3] = {1.5f, 1, .6f};
        speed = std::clamp(speed, 0, 2); if (speed != setSpeed) { setSpeed = speed; bL.peak(BUMP[speed], .9f, 2.6f); bR.copy(bL); }
        float dr = 1 + p[0] * p[0] * 9, bias = .15f + p[1] * .55f, post = 1 / powf(dr, .55f), age = p[5], mix = p[7], hiss = p[4] * p[4] * .02f * NOISE_[speed];
        float loss = Pole::coef(TOP[speed] * (1 - age * .78f) * (.75f + p[1] * .5f)), we = p[2] * p[2] * 190, fl = p[3] * p[3] * 22; static const float e = Pole::coef(3200), dc = Pole::coef(12);
        if (r.uni() < .0006f * age * age) dropTo = 1 - age * .7f * r.uni(); else if (r.uni() < .02f) dropTo = 1;
        for (int i = 0; i < BL; i++) {
            float x = L[i], y = R[i];
            // treble is boosted going on to the tape and cut coming off, so it saturates first
            emL += (x - emL) * e; emR += (y - emR) * e; float a = (x + (x - emL) * .8f) * dr, b = (y + (y - emR) * .8f) * dr;
            // each sample is magnetised partly by what came before (hysteresis); more bias means a more even recording
            float h = .35f * (1 - bias); mL = ftanh(a + h * mL * 1.6f + .04f * (1 - bias)); mR = ftanh(b + h * mR * 1.6f + .04f * (1 - bias)); a = mL * post; b = mR * post;
            deL += (a - deL) * e; deR += (b - deR) * e; a = deL + (a - deL) * .5556f; b = deR + (b - deR) * .5556f;
            a = dcL.hp(bL.run(a), dc); b = dcR.hp(bR.run(b), dc);
            m.put(a, b); wow += .55f / SR; wow -= floorf(wow); flu += 8.3f / SR; flu -= floorf(flu); drift += (r.bi() - drift) * .0004f;
            float d = 4 + we * (1.1f + fsin(wow) * .7f + fsin(wow * 2) * .2f + drift * 8) + fl * (1.1f + fsin(flu) + .4f * fsin(flu * 3)); d = std::max(d, 1.f);
            a = Mem::at(m.l.get(), m.w, d); b = Mem::at(m.r.get(), m.w, d + age * 1.5f);
            lossL[0] += (a - lossL[0]) * loss; lossL[1] += (lossL[0] - lossL[1]) * loss; lossR[0] += (b - lossR[0]) * loss; lossR[1] += (lossR[0] - lossR[1]) * loss; drop += (dropTo - drop) * .0008f;
            a = lossL[1] * drop + r.bi() * hiss; b = lossR[1] * drop + r.bi() * hiss; L[i] += (a - L[i]) * mix; R[i] += (b - R[i]) * mix;
        }
    }
};

class Fx {
    Mem m; Tape tape; Filter filt; Biquad q[2][3]; int type = 0; float s[16] = {}, ap[2][12] = {}, damp[8] = {}, lc[8] = {}, glideT = 0; float ph = 0, ph2 = 0; Rng rng; uint32_t rw = 0;
public:
    float meter = 0; // gain reduction or movement, for the display
    /** [p] smoothed and [t] exact values of this slot, starting at its type. */
    void run(const float* p0, const float* t0, const Clock& c, float* L, float* R) {
        int want = t0[1] > .5f ? std::clamp(iround(t0[0]), 0, X_COUNT - 1) : 0;
        if (want != type) { type = want; if (type) { m.clear(); tape = Tape(); filt.reset(); for (auto& a : q) for (auto& b : a) b = Biquad(); memset(s, 0, sizeof s); memset(ap, 0, sizeof ap); memset(damp, 0, sizeof damp); memset(lc, 0, sizeof lc); glideT = 0; rw = 0; } meter = 0; }
        if (!type) return; const float* p = p0 + 2; const float* t = t0 + 2; float sec = 60 / std::max(20.f, c.bpm);
        switch (type) {
            case X_EQ: eq(p, L, R); break;
            case X_COMP: comp(p, L, R); break;
            case X_DRIVE: drive(p, t, L, R); break;
            case X_CRUSH: crush(p, L, R); break;
            case X_CHORUS: case X_FLANGER: chorus(p, L, R); break;
            case X_PHASER: phaser(p, t, L, R); break;
            case X_DELAY: delay(p, t, sec, L, R); break;
            case X_ECHO: echo(p, t, sec, L, R); break;
            case X_REVERB: reverb(p, L, R); break;
            case X_TAPE: tape.run(p, iround(t[6]), m, L, R); break;
            case X_FILTER: filter(p, t, c, L, R); break;
            case X_PUMP: { double b = c.beat / divBeats(t[1]); float x = (float)(b - floor(b)), g = 1 - p[0] * powf(1 - clampf(x / (.1f + p[2] * .9f), 0, 1), .6f + p[3] * 3); if (!c.play) g = 1; gain(g, g, L, R); meter = 1 - g; break; }
            case X_TREM: { double b = c.beat / divBeats(t[0]); if (!c.play) { ph = frac(ph + BL / (SR * sec * divBeats(t[0]))); b = ph; } auto w = [&](float x) { x = frac(x); float y = .5f + .5f * fsin(x + .25f), z = x < .5f ? 1 : 0; return 1 - p[1] * (1 - (y + (z - y) * p[2])); }; float a = w((float)(b - floor(b))), d = w((float)(b - floor(b)) + p[3] * .5f); gain(a, d, L, R); meter = 1 - a; break; }
            case X_WIDTH: { float w = p[0] * 2, lo = Pole::coef(20 + p[1] * p[1] * 500); for (int i = 0; i < BL; i++) { float mid = (L[i] + R[i]) * .5f, sd = (L[i] - R[i]) * .5f; s[0] += (sd - s[0]) * lo; if (p[1] > .01f) sd -= s[0]; m.put(mid, 0); float h = Mem::at(m.l.get(), m.w, 480) * p[2] * .5f; sd = sd * w + h; L[i] = mid + sd; R[i] = mid - sd; } break; }
        }
    }
private:
    void gain(float a, float b, float* L, float* R) { if (s[15] == 0) { s[13] = s[14] = 1; s[15] = 1; } float x = (a - s[13]) / BL, y = (b - s[14]) / BL; for (int i = 0; i < BL; i++) { s[13] += x; s[14] += y; L[i] *= s[13]; R[i] *= s[14]; } }
    void eq(const float* p, float* L, float* R) {
        if (memcmp(s, p, 28)) { memcpy(s, p, 28); q[0][0].shelf(30 * powf(20, p[1]), p[0] * 18, false); q[0][1].peak(150 * powf(50, p[3]), .4f + p[4] * p[4] * 7, p[2] * 18); q[0][2].shelf(1500 * powf(9, p[6]), p[5] * 18, true); for (int i = 0; i < 3; i++) q[1][i].copy(q[0][i]); }
        float g = dbGain(p[7] * 18); for (int i = 0; i < BL; i++) { float a = L[i], b = R[i]; for (int k = 0; k < 3; k++) { a = q[0][k].run(a); b = q[1][k].run(b); } L[i] = a * g; R[i] = b * g; }
    }
    void comp(const float* p, float* L, float* R) {
        float th = -48 * p[0], ra = 1 - 1 / (1 + p[1] * p[1] * 19), at = Pole::coef(1 / (2 * PI * (.0002f + p[2] * p[2] * .1f))), re = Pole::coef(1 / (2 * PI * (.02f + p[3] * p[3]))), mk = dbGain(p[4] * 24);
        float pk = 0; for (int i = 0; i < BL; i++) { pk = std::max(fabsf(L[i]), fabsf(R[i])); float db = 20 * log10f(pk + 1e-6f), o = db - th, k = 6, red = o < -k / 2 ? 0 : o > k / 2 ? o * ra : (o + k / 2) * (o + k / 2) / (2 * k) * ra; s[0] += (red - s[0]) * (red > s[0] ? at : re); float g = powf(10, -s[0] * .05f) * mk; L[i] *= 1 + (g - 1) * p[5]; R[i] *= 1 + (g - 1) * p[5]; }
        meter = clampf(s[0] / 24, 0, 1);
    }
    static float bend(int k, float x) { switch (k) { case 0: return ftanh(x); case 1: return x > 0 ? ftanh(x) : ftanh(x * .6f) * 1.2f; case 2: return clampf(x, -1, 1); case 3: return fsin(x * .25f); default: { float a = fabsf(x); return (x < 0 ? -1.f : 1.f) * (1 - expf(-a * 2.5f)) * (.85f + .15f * fsin(x)); } } }
    void drive(const float* p, const float* t, float* L, float* R) {
        int k = iround(t[0]); float g = 1 + p[1] * p[1] * 40, o = p[3] * p[3] * 2 / powf(g, .3f), c = Pole::coef(600 * powf(30, p[2])); static const float dc = Pole::coef(15);
        for (int i = 0; i < BL; i++) for (int ch = 0; ch < 2; ch++) { float* d = ch ? R : L; float x = d[i], in = x * g, y = (bend(k, (s[ch] + in) * .5f) + bend(k, in)) * .5f; s[ch] = in; s[2 + ch] += (y - s[2 + ch]) * c; y = s[2 + ch]; s[4 + ch] += (y - s[4 + ch]) * dc; y -= s[4 + ch]; d[i] = x + (y * o - x) * p[4]; }
    }
    void crush(const float* p, float* L, float* R) {
        float lv = powf(2, 1 + (1 - p[0]) * 14), st = 1 / (1 + p[1] * p[1] * 60), c = Pole::coef(800 * powf(25, p[3]));
        for (int i = 0; i < BL; i++) { s[0] += st * (1 + rng.bi() * p[2] * .8f); if (s[0] >= 1) { s[0] -= floorf(s[0]); s[1] = floorf(L[i] * lv + .5f) / lv; s[2] = floorf(R[i] * lv + .5f) / lv; } s[3] += (s[1] - s[3]) * c; s[4] += (s[2] - s[4]) * c; L[i] += (s[3] - L[i]) * p[4]; R[i] += (s[4] - R[i]) * p[4]; }
    }
    void chorus(const float* p, float* L, float* R) {
        bool f = type == X_FLANGER; float inc = (f ? .03f : .1f) * powf(100, p[0]) / SR, dep = p[1] * (f ? 200 : 330), base = f ? 20 + p[3] * 240 : 420 + p[3] * 500, fb = p[2] * (f ? .93f : .6f);
        for (int i = 0; i < BL; i++) {
            ph += inc; ph -= floorf(ph); m.put(L[i] + s[0] * fb, R[i] + s[1] * fb); float a, b;
            if (f) { a = Mem::at(m.l.get(), m.w, base + dep * (1 + fsin(ph))); b = Mem::at(m.r.get(), m.w, base + dep * (1 + fsin(ph + .25f))); }
            else { a = b = 0; for (int v = 0; v < 3; v++) { a += Mem::at(m.l.get(), m.w, base + dep * (1 + fsin(ph + v / 3.f))); b += Mem::at(m.r.get(), m.w, base + dep * (1 + fsin(ph + v / 3.f + .17f))); } a *= .45f; b *= .45f; }
            s[0] = ftanh(a); s[1] = ftanh(b); float w = p[4]; L[i] = f ? (L[i] + a * w) / (1 + w * .4f) : L[i] * (1 - w * .4f) + a * w; R[i] = f ? (R[i] + b * w) / (1 + w * .4f) : R[i] * (1 - w * .4f) + b * w;
        }
    }
    void phaser(const float* p, const float* t, float* L, float* R) {
        int n = 4 + 2 * std::clamp(iround(t[4]), 0, 4); ph += lfoHz(p[0] * .7f) * BL / SR; ph -= floorf(ph); float k[2]; for (int c = 0; c < 2; c++) { float g = tanf(PI * clampf(200 * powf(30, clampf(p[3] + fsin(ph + c * .2f) * p[1] * .4f, 0, 1)), 30, 15000) / SR); k[c] = (g - 1) / (g + 1); }
        for (int i = 0; i < BL; i++) for (int c = 0; c < 2; c++) { float* d = c ? R : L; float x = d[i], y = x + s[c] * p[2] * .9f; for (int j = 0; j < n; j++) { float o = k[c] * y + ap[c][j]; ap[c][j] = y - k[c] * o; y = o; } s[c] = ftanh(y); d[i] = x + (y - x) * p[5] * .5f + y * p[5] * .1f; }
    }
    /** Times longer than the memory are halved, which keeps them on the beat. */
    static float fit(float T) { while (T > Mem::N - 4000) T *= .5f; return std::max(T, 64.f); }
    void delay(const float* p, const float* t, float sec, float* L, float* R) {
        float T = fit(divBeats(t[0]) * sec * SR), fb = p[1] * 1.02f, hi = Pole::coef(500 * powf(36, p[2])), lo = Pole::coef(20 * powf(60, p[3])); bool pp = t[4] > .5f; if (glideT == 0) glideT = T; float inc = .6f / SR;
        for (int i = 0; i < BL; i++) {
            glideT += (T - glideT) * .0003f; ph += inc; ph -= floorf(ph); float mo = p[5] * p[5] * 160 * (1 + fsin(ph)), a = Mem::at(m.l.get(), m.w, glideT + mo), b = Mem::at(m.r.get(), m.w, glideT + mo);
            s[0] += (a - s[0]) * hi; s[1] += (b - s[1]) * hi; s[2] += (s[0] - s[2]) * lo; s[3] += (s[1] - s[3]) * lo; float x = ftanh(s[0] - s[2]), y = ftanh(s[1] - s[3]);
            if (pp) m.put((L[i] + R[i]) * .6f + y * fb, x * fb); else m.put(L[i] + x * fb, R[i] + y * fb); L[i] = L[i] * std::min(1.f, 2 - 2 * p[6]) + x * std::min(1.f, 2 * p[6]); R[i] = R[i] * std::min(1.f, 2 - 2 * p[6]) + y * std::min(1.f, 2 * p[6]);
        }
    }
    void echo(const float* p, const float* t, float sec, float* L, float* R) {
        float T = fit(divBeats(t[0]) * sec * SR), dr = 1 + p[3] * p[3] * 6, hi = Pole::coef(900 * powf(12, p[4])); static const float lo = Pole::coef(140); if (glideT == 0) glideT = T;
        for (int i = 0; i < BL; i++) { // the motor takes time to change speed, which bends the pitch
            glideT += (T - glideT) * .00006f; ph += .7f / SR; ph -= floorf(ph); ph2 += 6.1f / SR; ph2 -= floorf(ph2); float w = p[2] * p[2] * (260 * (1 + fsin(ph)) + 18 * (1 + fsin(ph2)));
            float a = Mem::at(m.l.get(), m.w, glideT + w), b = Mem::at(m.r.get(), m.w, glideT + w + p[5] * 900), h3 = Mem::at(m.l.get(), m.w, (glideT + w) * .5f) * p[5] * .5f; s[0] += (a + h3 - s[0]) * hi; s[1] += (b + h3 - s[1]) * hi; s[2] += (s[0] - s[2]) * lo; s[3] += (s[1] - s[3]) * lo;
            float x = s[0] - s[2], y = s[1] - s[3]; m.put(ftanh((L[i] + x * p[1] * 1.15f) * dr) / sqrtf(dr), ftanh((R[i] + y * p[1] * 1.15f) * dr) / sqrtf(dr)); float d = std::min(1.f, 2 - 2 * p[6]), e = std::min(1.f, 2 * p[6]); L[i] = L[i] * d + x * e; R[i] = R[i] * d + y * e;
        }
    }
    void reverb(const float* p, float* L, float* R) {
        // eight delay lines feeding each other through a lossless matrix; the pre-delay lives in the right memory
        static const int D[8] = {1433, 1801, 2137, 2503, 2909, 3301, 3733, 4231}; static const int A[4] = {211, 347, 557, 773}; float sz = .35f + p[0] * 1.35f, rt = .25f * powf(60, p[1]), dm = Pole::coef(900 * powf(18, 1 - p[2])), lo = Pole::coef(20 * powf(40, p[4])), g[8], len[8]; constexpr uint32_t S = 8192, K = S - 1; float* ln = m.l.get(); float* pr = m.r.get();
        for (int j = 0; j < 8; j++) { len[j] = D[j] * sz; g[j] = powf(.001f, len[j] / (SR * rt)); } uint32_t pre = 1 + (uint32_t)(p[3] * p[3] * SR * .25f); float wd = p[5];
        for (int i = 0; i < BL; i++) {
            rw++; pr[rw & 16383] = (L[i] + R[i]) * .5f; float x = pr[(rw - pre) & 16383]; x -= (s[0] += (x - s[0]) * lo);
            for (int a = 0; a < 4; a++) { float* d = pr + 16384 + a * 1024; float z = d[(rw - (uint32_t)A[a]) & 1023], y = x - z * .62f; d[rw & 1023] = y; x = z + y * .62f; }
            ph += .31f / SR; ph -= floorf(ph); float v[8], sum = 0;
            for (int j = 0; j < 8; j++) { float b = len[j] + (j < 4 ? 7 * fsin(ph + j * .25f) + 8 : 0), f = floorf(b), u = b - f; uint32_t k = rw - (uint32_t)f; const float* d = ln + j * S; float y = d[k & K] + (d[(k - 1) & K] - d[k & K]) * u; damp[j] += (y - damp[j]) * dm; v[j] = damp[j] * g[j]; sum += v[j]; }
            sum *= .25f; for (int j = 0; j < 8; j++) ln[j * S + (rw & K)] = v[(j + 1) & 7] - sum + x * (j & 1 ? .5f : -.5f);
            float a = (v[0] - v[2] + v[4] - v[6]) * .9f, b = (v[1] - v[3] + v[5] - v[7]) * .9f, c = (a + b) * .5f; a = c + (a - c) * wd * 1.3f; b = c + (b - c) * wd * 1.3f; float d = std::min(1.f, 2 - 2 * p[6]), e = std::min(1.f, 2 * p[6]); L[i] = L[i] * d + a * e; R[i] = R[i] * d + b * e;
        }
    }
    void filter(const float* p, const float* t, const Clock& c, float* L, float* R) {
        float pk = 0; for (int i = 0; i < BL; i++) pk = std::max(pk, std::max(fabsf(L[i]), fabsf(R[i]))); s[0] += (pk - s[0]) * (pk > s[0] ? .3f : .01f); double b = c.beat / divBeats(t[4]); if (!c.play) { ph = frac(ph + BL * c.bpm / (60.f * SR) / divBeats(t[4])); b = ph; }
        float cut = p[1] + fsin((float)(b - floor(b))) * p[5] * .5f + s[0] * p[6], a[BL], d[BL]; std::copy(L, L + BL, a); std::copy(R, R + BL, d); filt.run(iround(t[0]), cutHz(cut), p[2], p[3], a, d, BL); for (int i = 0; i < BL; i++) { L[i] += (a[i] - L[i]) * p[7]; R[i] += (d[i] - R[i]) * p[7]; } meter = clampf(cut, 0, 1);
    }
};
