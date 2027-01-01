// Sixteen drum pads. Each one is a synthesised drum or a sample.
#pragma once
#include "filter.h"

enum DrumModel { K_808, K_909, K_HARD, S_808, S_909, CLAP, HAT_C, HAT_O, RIM, TOM, CONGA, COWBELL, CLAVE, CRASH, RIDE, SHAKER, ZAP, SAMPLE, D_MODELS };
enum DP { D_MODEL, D_TUNE, D_DECAY, D_TONE, D_SNAP, D_DRIVE, D_LVL, D_PANP, D_FILTER, D_CHOKE, D_SIZE };

struct Sample { std::vector<float> l, r; float rate = 1; }; // rate = file rate / engine rate

class Drums {
    struct V {
        bool on = false, rel = false; float vel = 0, rest = 1, restL = 0, restR = 0, lastL = 0, lastR = 0; double pos = 0; int t = 0;
        float ph[6] = {}, e1 = 1, e2 = 1, e3 = 1; Svf f1, f2, f3; Filter out; Rng r; const Sample* s = nullptr;
    } v[PADS];
    static float fall(float sec) { return expf(-1.f / (SR * std::max(sec, .0002f))); }
    /** Six clashing square waves, the source of analog cymbals. */
    static float metal(V& o, float k) { static const float H[6] = {205.3f, 304.4f, 369.6f, 522.7f, 540, 800}; float y = 0; for (int i = 0; i < 6; i++) { o.ph[i] += H[i] * k / SR; o.ph[i] -= floorf(o.ph[i]); y += o.ph[i] < .5f ? 1 : -1; } return y * .1667f; }
public:
    float flash[PADS] = {};
    std::atomic<Sample*> smp[PADS] = {};
    Drums() { for (int i = 0; i < PADS; i++) v[i].r.s = 1000u + (unsigned)i * 7919u; }
    bool idle() const { for (auto& o : v) if (o.on || fabsf(o.restL) + fabsf(o.restR) > 1e-5f) return false; return true; }
    void hit(int pad, float vel, const float* t) {
        if (pad < 0 || pad >= PADS) return;
        int ck = iround(t[DRUM0 + pad * D_SIZE + D_CHOKE]);
        for (int i = 0; i < PADS; i++) if (i != pad && ck && v[i].on && iround(t[DRUM0 + i * D_SIZE + D_CHOKE]) == ck) cut(v[i]);
        V& o = v[pad]; if (o.on) cut(o); uint32_t s = o.r.s; float rl = o.restL, rr = o.restR; o = V(); o.r.s = s; o.restL = rl; o.restR = rr;
        o.on = true; o.vel = vel; o.s = smp[pad].load(std::memory_order_acquire); flash[pad] = vel;
    }
    void allOff() { for (auto& o : v) if (o.on) cut(o); }
    /** Call before a sample is freed: nothing may still point to it. */
    void forget(const Sample* s) { for (auto& o : v) if (o.s == s) { if (o.on) cut(o); o.s = nullptr; } }

    void render(const float* p, const float* t, float* L, float* R) {
        static const float rc = fall(.0015f);
        for (int i = 0; i < PADS; i++) {
            flash[i] *= .992f; V& o = v[i]; const float* q = p + DRUM0 + i * D_SIZE;
            if (o.on) one(o, iround(t[DRUM0 + i * D_SIZE]), q, L, R);
            if (fabsf(o.restL) + fabsf(o.restR) > 1e-5f) for (int k = 0; k < BL; k++) { L[k] += o.restL; R[k] += o.restR; o.restL *= rc; o.restR *= rc; }
        }
    }
private:
    /** Stops a sound at once; what is left of its level fades within a few milliseconds. */
    static void cut(V& o) { o.on = false; o.restL += o.lastL; o.restR += o.lastR; o.lastL = o.lastR = 0; }
    static void one(V& o, int m, const float* q, float* L, float* R) {
        alignas(16) float a[BL], b[BL]; float tn = q[D_TUNE], dc = q[D_DECAY], tone = q[D_TONE], sn = q[D_SNAP], k = powf(2, tn), lp, bp, hp; bool stereo = false, end = false;
        auto env = [](float& e, float c) { float x = e; e *= c; return x; };
        auto osc = [](float& ph, float hz) { ph += hz / SR; ph -= floorf(ph); return fsin(ph); };
        switch (m) {
            case K_808: case K_909: case K_HARD: {
                static const float B[3] = {46, 52, 50}, SW[3] = {3, 5.5f, 8}, ST[3] = {.012f, .022f, .03f};
                int j = m - K_808; float base = B[j] * k, sw = SW[j] * (.3f + tone * 1.4f), c1 = fall((j ? .09f : .18f) + dc * dc * (j ? .5f : 1.6f)), c2 = fall(ST[j] * (.6f + tone)), c3 = fall(.0015f + sn * .004f);
                for (int i = 0; i < BL; i++) { float e = env(o.e1, c1), s = env(o.e2, c2), c = env(o.e3, c3), y = osc(o.ph[0], base * (1 + sw * s)); if (j == 2) y = ftanh(y * 3.5f) * .9f; a[i] = y * e * 1.1f + c * sn * (o.r.bi() * .6f + (j ? .5f : .2f)); }
                end = o.e1 < 1e-4f; break; }
            case S_808: case S_909: {
                bool n9 = m == S_909; float f1 = (n9 ? 185 : 172) * k, c1 = fall(.03f + dc * .12f), c2 = fall(.04f + dc * dc * .5f), c3 = fall(.006f), g = tanf(PI * clampf((1200 + tone * 6000) * (n9 ? 1.3f : 1), 100, 15000) / SR), gh = tanf(PI * (n9 ? 900.f : 1400.f) / SR);
                for (int i = 0; i < BL; i++) { float e = env(o.e1, c1), n = env(o.e2, c2), s = env(o.e3, c3), y = osc(o.ph[0], f1 * (1 + (n9 ? 1.2f : .5f) * s)) * .6f + osc(o.ph[1], f1 * 1.83f * (1 + s * .5f)) * .35f; o.f1.run(o.r.bi(), g, 1.1f, lp, bp, hp); float z = lp + bp * .5f; o.f2.run(z, gh, 1.2f, lp, bp, hp); a[i] = y * e * (1.15f - sn * .5f) + hp * n * (.3f + sn * 1.1f); }
                end = o.e1 < 1e-4f && o.e2 < 1e-4f; break; }
            case CLAP: {
                float c = fall(.05f + dc * dc * .5f), cb = fall(.006f), g = tanf(PI * clampf((700 + tone * 1600) * k, 100, 9000) / SR); int gap = (int)(SR * (.007f + sn * .009f));
                for (int i = 0; i < BL; i++, o.t++) { if (o.t && o.t % gap == 0 && o.t < gap * 4) o.e2 = 1; float e = o.t < gap * 3 ? env(o.e2, cb) : env(o.e1, c); o.f1.run(o.r.bi(), g, .55f, lp, bp, hp); a[i] = bp * e * 1.5f; }
                end = o.e1 < 1e-4f; break; }
            case HAT_C: case HAT_O: case CRASH: case RIDE: {
                float len = m == HAT_C ? .012f + dc * dc * .12f : m == HAT_O ? .08f + dc * dc * .7f : m == CRASH ? .35f + dc * dc * 2 : .3f + dc * dc * 1.8f, c = fall(len), c2 = fall(len * .12f);
                float nz = m == CRASH ? .8f : m == RIDE ? .15f : .35f + sn * .4f, g = tanf(PI * clampf((3500 + tone * 7500) * (m == RIDE ? .7f : 1), 100, 18000) / SR), g2 = tanf(PI * clampf((6000 + tone * 9000), 100, 19000) / SR);
                for (int i = 0; i < BL; i++) { float e = env(o.e1, c), s = env(o.e2, c2), y = metal(o, k * (m == RIDE ? 1.5f : 1)) * (1.2f - nz * .6f) + o.r.bi() * nz * .6f; o.f1.run(y, g, .9f, lp, bp, hp); float h = hp; o.f2.run(h, g2, .8f, lp, bp, hp); float ping = m == RIDE ? osc(o.ph[5], 2900 * k) * .12f * (.3f + s) : 0; a[i] = ((h * .7f + bp * .6f) * (e + s * sn * .8f) + ping * e) * 1.1f; }
                end = o.e1 < 1e-4f; break; }
            case RIM: { float c = fall(.006f + dc * .03f), c2 = fall(.0015f); for (int i = 0; i < BL; i++) { float e = env(o.e1, c); a[i] = (osc(o.ph[0], 1680 * k) * (.3f + tone * .6f) + osc(o.ph[1], 480 * k) * .7f) * e + o.r.bi() * env(o.e2, c2) * sn; } end = o.e1 < 1e-4f; break; }
            case TOM: case CONGA: { bool co = m == CONGA; float f = (co ? 210 : 110) * k, c = fall(.06f + dc * dc * (co ? .35f : .9f)), c2 = fall(.03f), c3 = fall(.004f); for (int i = 0; i < BL; i++) { float e = env(o.e1, c), s = env(o.e2, c2), n = env(o.e3, c3); a[i] = (osc(o.ph[0], f * (1 + s * (co ? .15f : .7f) * (.3f + tone))) + .2f * osc(o.ph[1], f * 1.59f) * s) * e + o.r.bi() * n * sn * .6f; } end = o.e1 < 1e-4f; break; }
            case COWBELL: { float c = fall(.05f + dc * dc * .5f), c2 = fall(.012f), g = tanf(PI * clampf((1200 + tone * 3000) * k, 100, 15000) / SR); for (int i = 0; i < BL; i++) { o.ph[0] = frac(o.ph[0] + 540 * k / SR); o.ph[1] = frac(o.ph[1] + 800 * k / SR); float y = (o.ph[0] < .5f ? .5f : -.5f) + (o.ph[1] < .5f ? .5f : -.5f); o.f1.run(y, g, .6f, lp, bp, hp); a[i] = bp * (env(o.e1, c) * .6f + env(o.e2, c2) * (.3f + sn)); } end = o.e1 < 1e-4f; break; }
            case CLAVE: { float c = fall(.012f + dc * .08f); for (int i = 0; i < BL; i++) a[i] = (osc(o.ph[0], (2000 + tone * 1000) * k) + sn * .3f * osc(o.ph[1], 5200 * k)) * env(o.e1, c) * .8f; end = o.e1 < 1e-4f; break; }
            case SHAKER: { float c = fall(.02f + dc * dc * .25f), at = SR * (.002f + (1 - sn) * .03f), g = tanf(PI * clampf((4000 + tone * 8000) * k, 100, 18000) / SR); for (int i = 0; i < BL; i++, o.t++) { float e = o.t < at ? o.t / at : env(o.e1, c); o.f1.run(o.r.bi(), g, .7f, lp, bp, hp); a[i] = bp * e * .9f; } end = o.e1 < 1e-4f; break; }
            case ZAP: { float c = fall(.04f + dc * dc * .6f), c2 = fall(.008f + tone * .12f); for (int i = 0; i < BL; i++) { float s = env(o.e2, c2), y = osc(o.ph[0], 70 * k * (1 + (20 + sn * 60) * s * s)); a[i] = (y + .3f * ftanh(y * 4)) * env(o.e1, c) * .8f; } end = o.e1 < 1e-4f; break; }
            default: { // sample: tone = start point, snap = attack softness, full decay = play to the end
                const Sample* s = o.s; if (!s || s->l.empty() || !(s->rate > 0 && s->rate <= 16)) { o.on = false; return; } stereo = true; double n = (double)s->l.size() - 1; if (!o.t) { o.pos = tone * .95 * n; o.t = 1; o.e2 = 0; }
                double st = s->rate * powf(2, tn * 2); float c = dc > .99f ? 1 : fall(.01f + dc * dc * 3), at = 1 / (SR * (.0005f + sn * sn * .4f));
                for (int i = 0; i < BL; i++) { if (o.pos >= n) { a[i] = b[i] = 0; end = true; continue; } size_t j = (size_t)o.pos; float x = (float)(o.pos - (double)j); o.e2 = std::min(1.f, o.e2 + at); float e = env(o.e1, c) * o.e2; a[i] = (s->l[j] + (s->l[j + 1] - s->l[j]) * x) * e; b[i] = (s->r[j] + (s->r[j + 1] - s->r[j]) * x) * e; o.pos += st; }
                if (o.e1 < 1e-4f) end = true; }
        }
        if (!stereo) std::copy(a, a + BL, b);
        float d = q[D_DRIVE], pre = 1 + d * d * 14, post = 1 / powf(pre, .4f); if (d > .005f) for (int i = 0; i < BL; i++) { a[i] = ftanh(a[i] * pre) * post; b[i] = ftanh(b[i] * pre) * post; }
        float f = q[D_FILTER]; if (f < -.01f) o.out.run(F_LP12, cutHz(1 + f * .8f), .25f, 0, a, b, BL); else if (f > .01f) o.out.run(F_HP12, cutHz(f * .8f), .25f, 0, a, b, BL);
        float g = o.vel * q[D_LVL] * q[D_LVL] * 1.25f, pn = q[D_PANP], gl = g * std::min(1.f, 1 - pn), gr = g * std::min(1.f, 1 + pn);
        for (int i = 0; i < BL; i++) { a[i] *= gl; b[i] *= gr; L[i] += a[i]; R[i] += b[i]; }
        o.lastL = a[BL - 1]; o.lastR = b[BL - 1]; if (end) cut(o);
    }
};
