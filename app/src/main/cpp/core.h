// Shared constants, parameter numbering and small DSP helpers.
#pragma once
#include <algorithm>
#include <atomic>
#include <cmath>
#include <cstdint>
#include <cstring>
#include <memory>
#include <vector>

constexpr int SR = 48000;      // engine rate; AAudio converts if the device differs
constexpr int BL = 32;         // everything is computed in blocks of this many frames
constexpr int TRACKS = 8;      // instrument tracks
constexpr int MASTER = 8, RET_A = 9, RET_B = 10, BUSES = 11;
constexpr int SCENES = 16, PADS = 16, SLOTS = 4, NP = 288;
constexpr int PPQ = 96, STEP = PPQ / 4, BAR = PPQ * 4;
constexpr float PI = 3.14159265358979f;

// Parameter numbers inside a track. Params.kt must list the same numbers.
enum P {
    A_TYPE, A_WT, A_SHAPE, A_SPREAD, A_OCT, A_SEMI, A_FINE, A_LEVEL,
    B_TYPE, B_WT, B_SHAPE, B_SPREAD, B_OCT, B_SEMI, B_FINE, B_LEVEL,
    SUB, NOISE, FM, RING, F_TYPE, CUT, RES, F_DRIVE, F_ENV, F_KEY,
    AMP_A, AMP_D, AMP_S, AMP_R, FIL_A, FIL_D, FIL_S, FIL_R,
    L1_SHAPE, L1_RATE, L1_SYNC, L1_DEPTH, L1_DEST, L2_SHAPE, L2_RATE, L2_SYNC, L2_DEPTH, L2_DEST,
    MODE, GLIDE, WIDTH, VEL_AMP, VEL_FIL, ENV_POS, ENV_PITCH, DRIFT, GAIN,
    ARP_ON, ARP_MODE, ARP_RATE, ARP_OCT, ARP_GATE, HP_CUT, HP_RES,
    T_TYPE = 63, VOL = 64, PAN, SEND_A, SEND_B, MUTE, SOLO,
    FX0 = 72,     // SLOTS x (type, on, 8 values)
    DRUM0 = 128   // PADS x (model, tune, decay, tone, snap, drive, level, pan, filter, choke)
};
// The master bus uses the instrument numbers for its tape machine.
enum M { T_DRIVE, T_BIAS, T_WOW, T_FLUTTER, T_HISS, T_AGE, T_SPEED, T_MIX, T_ON, T_STOPTIME, LIM_ON, LIM_GAIN };

inline float clampf(float x, float a, float b) { return x < a ? a : x > b ? b : x; }
inline float cutHz(float x) { return 20.f * powf(1000.f, clampf(x, 0, 1)); }
inline float attackSec(float x) { return .001f * powf(10000.f, x); }
inline float decaySec(float x) { return .005f * powf(3000.f, x); }
inline float lfoHz(float x) { return .05f * powf(600.f, x); }
inline float faderGain(float v) { return 2.f * v * v * v; }
inline float dbGain(float db) { return powf(10.f, db * .05f); }
inline float noteHz(float n) { return 440.f * powf(2.f, (n - 69.f) / 12.f); }
inline int iround(float x) { return (int)lrintf(x); }
inline float frac(float x) { return x - floorf(x); }

// Lengths in beats that tempo-locked effects, LFOs and the arpeggiator choose from.
constexpr int DIVS = 12;
constexpr float DIV[DIVS] = {16, 8, 4, 2, 1.5f, 1, .75f, .5f, 1.f / 3, .25f, 1.f / 6, .125f};
inline float divBeats(float v) { return DIV[std::clamp(iround(v), 0, DIVS - 1)]; }

/** sin(2*pi*t) for any t, good to about 0.0005. */
inline float fsin(float t) {
    float x = t - floorf(t) - .5f, z = x * x;
    return -x * (6.283185f - z * (41.341702f - z * (81.605249f - z * (76.705860f - z * (42.058694f - z * 15.094643f)))));
}
/** tanh-like curve, exact at 0 and limited to +-1. */
inline float ftanh(float x) {
    x = clampf(x, -3.f, 3.f);
    float z = x * x;
    return x * (27.f + z) / (27.f + 9.f * z);
}

struct Rng {
    uint32_t s = 0x1234567;
    float uni() { s ^= s << 13; s ^= s >> 17; s ^= s << 5; return (float)(s >> 8) * (1.f / 16777216.f); }
    float bi() { return uni() * 2.f - 1.f; }
};

/** One-pole low-pass; hp() gives what it removed. */
struct Pole {
    float z = 0;
    static float coef(float hz) { return 1.f - expf(-2.f * PI * hz / SR); }
    float lp(float x, float c) { z += (x - z) * c; return z; }
    float hp(float x, float c) { z += (x - z) * c; return x - z; }
};

/** Standard second-order section. */
struct Biquad {
    float b0 = 1, b1 = 0, b2 = 0, a1 = 0, a2 = 0, x1 = 0, x2 = 0;
    float run(float x) { float y = b0 * x + x1; x1 = b1 * x - a1 * y + x2; x2 = b2 * x - a2 * y; return y; }
    void copy(const Biquad& o) { b0 = o.b0; b1 = o.b1; b2 = o.b2; a1 = o.a1; a2 = o.a2; }
    void norm(float a0) { b0 /= a0; b1 /= a0; b2 /= a0; a1 /= a0; a2 /= a0; }
    void peak(float hz, float q, float db) {
        float A = powf(10.f, db / 40), w = 2 * PI * hz / SR, c = cosf(w), al = sinf(w) / (2 * q);
        b0 = 1 + al * A; b1 = -2 * c; b2 = 1 - al * A; a1 = b1; a2 = 1 - al / A; norm(1 + al / A);
    }
    void shelf(float hz, float db, bool high) {
        float A = powf(10.f, db / 40), w = 2 * PI * hz / SR, c = cosf(w) * (high ? -1.f : 1.f), s = sinf(w) * .7071f * 2 * sqrtf(A) , k = high ? -1.f : 1.f;
        b0 = A * ((A + 1) - (A - 1) * c + s); b1 = k * 2 * A * ((A - 1) - (A + 1) * c); b2 = A * ((A + 1) - (A - 1) * c - s);
        a1 = k * -2 * ((A - 1) + (A + 1) * c); a2 = (A + 1) + (A - 1) * c - s; norm((A + 1) + (A - 1) * c + s);
    }
};

/** Exponential ADSR, advanced one block at a time and ramped in between. */
struct Adsr {
    enum St { OFF, ATT, DEC, REL } st = OFF;
    float v = 0;
    void on() { st = ATT; }
    void off() { if (st != OFF) st = REL; }
    float step(float a, float d, float s, float r) {
        auto k = [](float sec) { return 1.f - expf(-(float)BL / (SR * std::max(sec, .0005f))); };
        switch (st) {
            case OFF: v = 0; break;
            case ATT: v += (1.3f - v) * k(attackSec(a) * .68f); if (v >= 1) { v = 1; st = DEC; } break;
            case DEC: v += (s - v) * k(decaySec(d) * .33f); break;
            case REL: v += (-.001f - v) * k(decaySec(r) * .33f); if (v <= 0) { v = 0; st = OFF; } break;
        }
        return v;
    }
};

/** Single-producer, single-consumer queue. */
template <class T, int N> struct Ring {
    T d[N]; std::atomic<uint32_t> w{0}, r{0};
    bool push(const T& x) { uint32_t a = w.load(std::memory_order_relaxed); if (a - r.load(std::memory_order_acquire) >= N) return false; d[a % N] = x; w.store(a + 1, std::memory_order_release); return true; }
    bool pop(T& x) { uint32_t a = r.load(std::memory_order_relaxed); if (a == w.load(std::memory_order_acquire)) return false; x = d[a % N]; r.store(a + 1, std::memory_order_release); return true; }
};
