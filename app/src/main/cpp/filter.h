// The filter section. Every model is solved without a delay in the feedback loop, so tuning holds up to high cutoffs.
#pragma once
#include "core.h"

enum FilterType { F_LP12, F_LP24, F_HP12, F_HP24, F_BP, F_NOTCH, F_LADDER, F_JP12, F_JP24, F_JPBP, F_JPHP, F_303, F_COUNT };

/** State-variable core. */
struct Svf {
    float a = 0, b = 0;
    inline void run(float x, float g, float k, float& lp, float& bp, float& hp) {
        hp = (x - (g + k) * a - b) / (1 + g * (g + k)); bp = g * hp + a; a = g * hp + bp; lp = g * bp + b; b = g * bp + lp;
    }
};

/** Stereo multi-model filter. */
class Filter {
    struct Ch { Svf s1, s2; float z[4] = {}, hz = 0; } c[2];
    float g0 = -1, k0 = 0;
public:
    void reset() { c[0] = Ch(); c[1] = Ch(); g0 = -1; }
    /** [hz] cutoff, [res] 0..1, [drive] 0..1. Cutoff and resonance glide over the block. */
    void run(int type, float hz, float res, float drive, float* L, float* R, int n) {
        res = clampf(res, 0, 1); float tune = type == F_303 ? 1.41421f : 1; // the diode ladder rings at 0.707 of its pole frequency
        float g = tanf(PI * clampf(hz * tune, 16, 21500) / SR), k;
        switch (type) { case F_LADDER: k = res * 4.3f; break; case F_303: k = res * 18.2f; break; default: k = 2 - 1.97f * sqrtf(res); }
        if (g0 < 0) { g0 = g; k0 = k; }
        float pre = 1 + drive * drive * 11, post = 1 / sqrtf(pre); const int Q = 8;
        for (int o = 0; o < n; o += Q) {
            int m = std::min(Q, n - o); float u = (float)(o + m) / n, gg = g0 + (g - g0) * u, kk = k0 + (k - k0) * u;
            for (int ch = 0; ch < 2; ch++) chunk(type, c[ch], gg, kk, res, drive, pre, post, (ch ? R : L) + o, m);
        }
        g0 = g; k0 = k;
    }
private:
    static void chunk(int type, Ch& s, float g, float k, float res, float drive, float pre, float post, float* x, int n) {
        float l, b, h;
        switch (type) {
            case F_LADDER: { // four equal poles, saturating input, feedback around all of them
                float G = g / (1 + g), q = 1 / (1 + g), G2 = G * G, D = 1 / (1 + k * G2 * G2), comp = 1 + k * .35f;
                for (int i = 0; i < n; i++) {
                    float S = q * (G2 * G * s.z[0] + G2 * s.z[1] + G * s.z[2] + s.z[3]); float y = x[i] * pre * comp; y = ftanh((y - k * S) * D);
                    for (float& z : s.z) { float v = (y - z) * G; y = v + z; z = y + v; }
                    x[i] = y * post * 1.1f;
                } break; }
            case F_303: { // diode ladder: coupled stages, half-size first capacitor; oscillates at k = 17
                float h2 = g * .5f, a4 = h2 / (1 + g), q4 = 1 / (1 + g), q3 = 1 / (1 + g - h2 * a4), a3 = h2 * q3, q2 = 1 / (1 + g - h2 * a3), a2 = h2 * q2, q1 = 1 / (1 + g - g * a2);
                float Pu = g * q1 * a2 * a3 * a4, comp = 1 + k * .28f; static const float hc = Pole::coef(40);
                for (int i = 0; i < n; i++) {
                    float b4 = s.z[3] * q4, b3 = (s.z[2] + h2 * b4) * q3, b2 = (s.z[1] + h2 * b3) * q2, b1 = (s.z[0] + g * b2) * q1;
                    float Qv = ((b1 * a2 + b2) * a3 + b3) * a4 + b4, in = x[i] * pre * comp, y4 = (Pu * in + Qv) / (1 + k * Pu), u = ftanh((in - k * y4) * .8f) * 1.25f;
                    float y1 = g * q1 * u + b1, y2 = a2 * y1 + b2, y3 = a3 * y2 + b3; y4 = a4 * y3 + b4;
                    s.z[0] = 2 * y1 - s.z[0]; s.z[1] = 2 * y2 - s.z[1]; s.z[2] = 2 * y3 - s.z[2]; s.z[3] = 2 * y4 - s.z[3];
                    s.hz += (y4 - s.hz) * hc; x[i] = ftanh((y4 - s.hz) * 1.4f) * post * 1.1f;
                } break; }
            case F_JP12: case F_JP24: case F_JPBP: case F_JPHP: {
                // JP-8000 flavour: clean first stage, all resonance in the second, which is limited so it screams without exploding; level dips as it rings
                float cut = 1 / (1 + res * .9f), kw = type == F_JP12 ? k : 1.42f;
                for (int i = 0; i < n; i++) {
                    float v = x[i] * pre; if (drive > .001f) v = ftanh(v);
                    if (type != F_JP12) { s.s1.run(v, g, kw, l, b, h); v = type == F_JPHP ? h : type == F_JPBP ? b * 1.4f : l; }
                    v *= cut; s.s2.a = clampf(s.s2.a, -1.6f, 1.6f); s.s2.run(v, g, std::max(k, .035f), l, b, h);
                    x[i] = (type == F_JPHP ? h : type == F_JPBP ? b : l) * post * 1.15f;
                } break; }
            default: {
                bool two = type == F_LP24 || type == F_HP24;
                for (int i = 0; i < n; i++) {
                    float v = x[i] * pre; if (drive > .001f) v = ftanh(v);
                    s.s2.a = clampf(s.s2.a, -3, 3);
                    if (two) { s.s1.run(v, g, 1.3f, l, b, h); v = type == F_HP24 ? h : l; }
                    s.s2.run(v, g, k, l, b, h);
                    x[i] = (type == F_LP12 || type == F_LP24 ? l : type == F_HP12 || type == F_HP24 ? h : type == F_BP ? b * std::max(k, .3f) : l + h) * post;
                } }
        }
    }
};
