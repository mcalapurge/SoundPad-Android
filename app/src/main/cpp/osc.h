// Oscillators: band-limited classic waves, a 7-voice super saw, and wavetables.
#pragma once
#include "core.h"
#include <complex>

/** 16 tables x 16 frames x 10 octave bands of 2048 samples, computed once at start-up. */
class Wavetables {
public:
    static constexpr int TABLES = 16, FRAMES = 16, LEN = 2048, BANDS = 10;
    static const Wavetables& get() { static const Wavetables w; return w; }
    const float* wave(int t, int f, int b) const { return &data[(size_t)((t * FRAMES + f) * BANDS + b) * (LEN + 1)]; }
    /** The band whose top harmonic stays below the Nyquist limit for this phase step. */
    static int band(float inc) { int b = 0; float h = inc * 1024.f; while (h > .5f && b < BANDS - 1) { h *= .5f; b++; } return b; }
private:
    std::vector<float> data;
    using C = std::complex<float>;
    static void fft(std::vector<C>& a, bool inv) {
        int n = (int)a.size();
        for (int i = 1, j = 0; i < n; i++) { int bit = n >> 1; for (; j & bit; bit >>= 1) j ^= bit; j ^= bit; if (i < j) std::swap(a[i], a[j]); }
        for (int len = 2; len <= n; len <<= 1) {
            std::vector<C> w(len / 2);
            for (int i = 0; i < len / 2; i++) w[i] = std::polar(1.f, 2 * PI * i / len * (inv ? 1 : -1));
            for (int i = 0; i < n; i += len) for (int j = 0; j < len / 2; j++) { C u = a[i + j], v = a[i + j + len / 2] * w[j]; a[i + j] = u + v; a[i + j + len / 2] = u - v; }
        }
    }
    static float s(float x) { return sinf(2 * PI * x); }
    static float saw(float x) { return 2 * frac(x) - 1; }
    /** Sum of harmonics with an amplitude rule. */
    template <class F> static float add(float x, int n, F amp) { float y = 0; for (int h = 1; h <= n; h++) y += s(x * h) * amp(h); return y; }
    static float formant(float h, float c, float w) { float d = (h - c) / w; return expf(-d * d); }
    static float shape(int t, float m, float x) {
        switch (t) {
            case 0: { float a[4] = {s(x), 1 - 4 * fabsf(frac(x + .25f) - .5f), -saw(x), x < .5f ? 1.f : -1.f}; float p = m * 2.999f; int i = (int)p; return a[i] + (a[i + 1] - a[i]) * (p - i); }
            case 1: return x < .5f - m * .46f ? 1.f : -1.f;
            case 2: return add(x, 2 + (int)(m * 46), [](int h) { return 1.f / h; });
            case 3: { // vowels A E I O U for a voice near 130 Hz
                static const float f[5][3] = {{5.6f, 8.4f, 18.8f}, {4, 15, 19}, {2.1f, 17.6f, 23}, {3.5f, 6.2f, 18.5f}, {2.5f, 4.6f, 17.3f}};
                float p = m * 3.999f; int i = (int)p; float q = p - i, c[3]; for (int k = 0; k < 3; k++) c[k] = f[i][k] + (f[i + 1][k] - f[i][k]) * q;
                return add(x, 40, [&](int h) { return .12f / h + formant(h, c[0], 1.6f) + .6f * formant(h, c[1], 2) + .3f * formant(h, c[2], 2.5f); }); }
            case 4: return s(x + (.1f + m * .9f) * s(x * 7) * .35f) + .4f * s(x * 3 + m * .5f * s(x * 11));
            case 5: return s(x + m * 1.1f * s(x));
            case 6: return s(x + m * .8f * s(x * 2) + m * .25f * s(x * 5));
            case 7: { float r = 1 + m * 7; return saw(x * r) * (1 - x * .6f); }
            case 8: { static const int d[9] = {1, 2, 3, 4, 6, 8, 10, 12, 16}; float y = 0; for (int k = 0; k < 9; k++) y += s(x * d[k]) * clampf(m * 9 - k + 1, 0, 1) * (k ? .7f : 1); return y; }
            case 9: return s(x) + m * (.5f * s(x * 13) + .4f * s(x * 19 + .2f) + .3f * s(x * 31 + .6f)) + .3f * s(x * 5) * (1 - m);
            case 10: { float n = powf(2, 1 + (1 - m) * 5); return floorf(s(x) * n + .5f) / n; }
            case 11: return tanhf(s(x + .45f * m * s(x * 3)) * (1 + 5 * m)) + .4f * m * s(x * (2 + iround(m * 5)) + .3f * s(x * 2));
            case 12: return add(x, 36, [&](int h) { return (formant(h, 4 + m * 3, 2) + .5f * formant(h, 12 + m * 10, 4)) * (.6f + .4f * s(h * .37f)) + (h == 1 ? .8f : 0); });
            case 13: return s(x) * s(x * (2 + iround(m * 3))) + .6f * s(x * 9 + m * s(x * 4)) * m;
            case 14: return s((1 + m * 5) * .25f * s(x) + .02f);
            default: { // drifting random spectrum
                float y = 0; for (int h = 1; h < 48; h++) { float r = frac(sinf(h * 12.9898f) * 43758.5f), q = frac(sinf(h * 78.233f) * 12543.1f); y += s(x * h + r) * (.3f + .7f * fabsf(s(q + m * (1 + iround(q * 2))))) / powf(h, .8f); } return y; }
        }
    }
    Wavetables() : data((size_t)TABLES * FRAMES * BANDS * (LEN + 1)) {
        std::vector<C> f(LEN), g(LEN);
        for (int t = 0; t < TABLES; t++) for (int fr = 0; fr < FRAMES; fr++) {
            for (int i = 0; i < LEN; i++) f[i] = shape(t, fr / (FRAMES - 1.f), (i + .5f) / LEN);
            fft(f, false); f[0] = 0; float gain = 0;
            for (int b = 0; b < BANDS; b++) {
                int top = (LEN / 2) >> b; std::fill(g.begin(), g.end(), C(0));
                for (int h = 1; h < top + (b == BANDS - 1); h++) { float w = h > top * .75f ? (float)(top - h + 1) / (top * .25f + 1) : 1; g[h] = f[h] * w; g[LEN - h] = f[LEN - h] * w; }
                fft(g, true);
                // equal loudness between frames, with a limit on peaks
                if (b == 0) { float e = 0, pk = 0; for (auto& c : g) { e += c.real() * c.real(); pk = std::max(pk, fabsf(c.real())); } gain = std::min(.6f / sqrtf(e / LEN + 1e-9f), 1.3f / (pk + 1e-9f)); }
                float* o = const_cast<float*>(wave(t, fr, b)); for (int i = 0; i < LEN; i++) o[i] = g[i].real() * gain; o[LEN] = o[0];
            }
        }
    }
};

enum OscType { O_SAW, O_SQUARE, O_TRI, O_SINE, O_SUPER, O_TABLE };

/** One oscillator of a voice, with up to seven detuned copies spread over the stereo field. */
struct Osc {
    static constexpr int N = 8;
    alignas(16) float ph[N] = {}; float pos = 0;
    void start(Rng& r, bool soft) { for (float& p : ph) p = soft ? r.uni() : 0; if (!soft) ph[0] = 0; }

    static inline float saw(float t, float inc, float inv) { float u = std::max(0.f, 1 - t * inv), v = std::max(0.f, 1 - (1 - t) * inv); return 2 * t - 1 + u * u - v * v; }

    /** Writes n frames. [pm] shifts the phase (in cycles) of every wave except the super saw. */
    void render(int type, int table, float shape, float spread, float width, float hz, const float* pm, float* L, float* R, int n) {
        alignas(16) float inc[N] = {}, gl[N] = {}, gr[N] = {}, inv[N] = {}; int lanes = 1; float base = clampf(hz / SR, 0, .45f);
        static const float OFS[7] = {0, -.11002313f, .10745242f, -.06288439f, .06216538f, -.01952356f, .01991221f};
        static const float PANS[7] = {0, -.9f, .9f, .6f, -.6f, -.3f, .3f};
        if (type == O_SUPER) {
            // Detune and mix curves measured from a JP-8000 (A. Szabo, 2010)
            double x = clampf(shape, 0, 1);
            static const double K[12] = {.0030115596, .6717417634, -24.1878824391, 404.2703938388, -3425.0836591318, 17019.9518580080, -53046.9642751875, 106649.6679158292, -138150.6761080548, 111363.4808729368, -50818.8652045924, 10028.7312891634};
            double d = 0; for (int i = 11; i >= 0; i--) d = d * x + K[i];
            float m = spread, c = -.55366f * m + .99785f, sd = std::max(0.f, -.73764f * m * m + 1.2841f * m + .044372f); lanes = 7;
            for (int i = 0; i < 7; i++) { inc[i] = std::min(.45f, base * (1 + OFS[i] * (float)d)); float g = (i ? sd : c) * .55f, p = PANS[i] * width; gl[i] = g * sqrtf(1 - p); gr[i] = g * sqrtf(1 + p); }
        } else if (spread > .01f) {
            lanes = 5; float g = .5f;
            for (int i = 0; i < 5; i++) { inc[i] = std::min(.45f, base * (1 + OFS[i] * spread * spread * .6f)); float p = PANS[i] * width; gl[i] = g * sqrtf(1 - p); gr[i] = g * sqrtf(1 + p); }
        } else { inc[0] = base; gl[0] = gr[0] = 1; }
        for (int i = 0; i < N; i++) inv[i] = inc[i] > 1e-7f ? 1 / inc[i] : 0;
        if (type == O_SUPER) {
            for (int k = 0; k < n; k++) { float l = 0, r = 0; for (int i = 0; i < N; i++) { float t = ph[i] + inc[i]; t -= t >= 1 ? 1.f : 0.f; ph[i] = t; float y = saw(t, inc[i], inv[i]); l += y * gl[i]; r += y * gr[i]; } L[k] = l; R[k] = r; }
            return;
        }
        for (int k = 0; k < n; k++) L[k] = R[k] = 0;
        auto lane = [&](auto f) {
            for (int i = 0; i < lanes; i++) { float t = ph[i], a = inc[i], q = inv[i], x = gl[i], y = gr[i];
                for (int k = 0; k < n; k++) { t += a; t -= t >= 1 ? 1.f : 0.f; float s = f(pm ? frac(t + pm[k]) : t, a, q, k); L[k] += s * x; R[k] += s * y; } ph[i] = t; }
        };
        switch (type) {
            case O_SAW: lane([](float t, float a, float q, int) { return saw(t, a, q) * .8f; }); break;
            case O_SQUARE: { float w = .5f - clampf(shape, 0, 1) * .46f; lane([w](float t, float a, float q, int) { float u = t + w; u -= u >= 1 ? 1.f : 0.f; return (saw(t, a, q) - saw(u, a, q)) * .7f; }); break; }
            case O_TRI: lane([](float t, float, float, int) { return 1 - 4 * fabsf(t - .5f); }); break;
            case O_SINE: { float w = shape * .6f; lane([w](float t, float, float, int) { return fsin(t + w * fsin(t)); }); break; }
            default: { // the position glides over the block so sweeps stay smooth
                auto& W = Wavetables::get(); int tb = std::clamp(table, 0, Wavetables::TABLES - 1), b = Wavetables::band(base);
                float p0 = pos, dp = (clampf(shape, 0, 1) * (Wavetables::FRAMES - 1.001f) - pos) / n; pos += dp * n;
                const float* w0 = W.wave(tb, 0, b); constexpr int ST = Wavetables::BANDS * (Wavetables::LEN + 1);
                lane([=](float t, float, float, int k) {
                    float p = p0 + dp * (k + 1); int f = std::clamp((int)p, 0, Wavetables::FRAMES - 2); float q = p - f, x = t * Wavetables::LEN; int i = std::min((int)x, Wavetables::LEN - 1); x -= i;
                    const float* a = w0 + f * ST + i; const float* c = a + ST; float u = a[0] + (a[1] - a[0]) * x, v = c[0] + (c[1] - c[0]) * x; return u + (v - u) * q; });
            }
        }
    }
};
