// Sequencer, mixer and everything in between. One producer thread (the app's main thread) talks to one audio thread.
#pragma once
#include "drum.h"
#include "fx.h"
#include "synth.h"
#include <array>
#include <cstdio>

struct Note { int start, len, pitch; float vel; };
struct Lane { int param; std::vector<float> v; };              // one value per step, NaN = leave alone
struct Clip { int len = BAR; std::vector<Note> notes; std::vector<Lane> lanes; };
struct Block { int start, len, clip, offset; };                // all in ticks
struct Song { std::vector<Block> b[TRACKS]; int end = 0, loopA = 0, loopB = 0; bool loop = false; };
struct Taken { int track, slot, start, len, pitch; float vel; }; // a note played while recording

enum CmdType { C_NOTE_ON, C_NOTE_OFF, C_PLAY, C_STOP, C_LAUNCH, C_PANIC, C_SEEK, C_FREE };
struct Cmd { int type, track, a; float v; };

class Engine {
    // song position in 1/65536 tick, whole numbers so that no note is ever missed or doubled at a boundary
    static constexpr int64_t U = 65536;
    struct Sounding { int pitch; int64_t off; };
    struct Live { int pitch, slot, start; int64_t at; float vel; };
    struct Track {
        Synth synth; Drums drums; Fx fx[SLOTS]; int slot = -1, queued = -2; int64_t launched = 0; Sounding on[48]; int nOn = 0; Live live[16]; int nLive = 0;
        int curSlot = -1; int64_t curPos = 0; int quiet = 0;
        // arpeggiator
        struct H { int pitch; float vel; } held[16]; int nHeld = 0, arpStep = 0, arpNote[8], nArp = 0; int64_t arpOff = 0;
    };
    struct Bus { Fx fx[SLOTS]; float gl = 0, gr = 0; int quiet = 0; };

    std::atomic<float> par[BUSES][NP]; std::atomic<uint8_t> hand[TRACKS][NP]; // hand = moved by the player, overrides automation
    float tgt[BUSES][NP] = {}, eff[BUSES][NP] = {}; uint8_t autoOn[TRACKS][NP] = {};
    Track tr[TRACKS]; Bus bus[BUSES]; std::atomic<Clip*> clips[TRACKS][SCENES] = {}; std::atomic<Song*> song{nullptr};
    Ring<Cmd, 512> cmds; int64_t pos = 0, free_ = 0; double rem = 0; bool playing = false; Rng rng;
    Tape tape; Mem tapeMem, stopMem; double stopAt = 0; float stopRate = 1, stopMix = 0; float limEnv = 1; Mem limMem; float clickPh = 0, clickEnv = 0, clickHz = 0;
    float fifo[BL * 2]; int have = 0;
    struct Dead { void* p; int kind; uint64_t when; }; std::vector<Dead> dead;

public:
    std::atomic<float> bpm{120}, swing{0}; std::atomic<bool> songMode{false}, metro{false}, rec{false}, tapeStop{false}; std::atomic<int> quant{BAR}, stem{-1}, scopeTrack{MASTER};
    std::atomic<uint64_t> blocks{0}; Ring<Taken, 256> taken;
    // read by the screen
    std::atomic<double> uiPos{0}; std::atomic<bool> uiPlaying{false}; std::atomic<int> uiSlot[TRACKS], uiQueued[TRACKS]; std::atomic<float> uiClip[TRACKS]; float peak[BUSES][2] = {}, fxMeter[BUSES][SLOTS] = {}, reduction = 0; float scope[2048] = {}; uint32_t scopeW = 0;

    Engine() {
        Wavetables::get(); for (auto& b : par) for (auto& x : b) x = 0; for (auto& b : hand) for (auto& x : b) x = 0;
        for (int i = 0; i < TRACKS; i++) { uiSlot[i] = -1; uiQueued[i] = -2; uiClip[i] = 0; }
    }
    ~Engine() { for (auto& t : clips) for (auto& c : t) delete c.load(); delete song.load(); for (auto& t : tr) for (auto& s : t.drums.smp) delete s.load(); for (auto& d : dead) kill(d); }

    // ---- called by the app ----
    void set(int b, int id, float v, bool byHand) { if (b < 0 || b >= BUSES || id < 0 || id >= NP || !std::isfinite(v)) return; par[b][id].store(v, std::memory_order_relaxed); if (byHand && b < TRACKS) hand[b][id].store(1, std::memory_order_relaxed); }
    void send(const Cmd& c) { cmds.push(c); }
    void putClip(int t, int s, Clip* c) { retire(clips[t][s].exchange(c, std::memory_order_acq_rel), 0); }
    void putSong(Song* s) { retire(song.exchange(s, std::memory_order_acq_rel), 1); }
    void putSample(int t, int pad, Sample* s) { retire(tr[t].drums.smp[pad].exchange(s, std::memory_order_acq_rel), 2); }
    float value(int b, int id) const { return eff[b][id]; }
    bool automated(int b, int id) const { return b < TRACKS && autoOn[b][id] && !hand[b][id].load(std::memory_order_relaxed); }
    float flash(int t, int pad) const { return tr[t].drums.flash[pad]; }
    float env(int t) const { return tr[t].synth.env; }
    int voices() const { int n = 0; for (auto& t : tr) n += t.synth.sounding(); return n; }

    // ---- called by the audio thread ----
    void render(float* out, int n) {
#if defined(__aarch64__)
        uint64_t f; asm volatile("mrs %0, fpcr" : "=r"(f)); asm volatile("msr fpcr, %0" : : "r"(f | (1ull << 24))); // tiny numbers become zero, which keeps fading tails cheap
#endif
        while (n > 0) { if (!have) { block(); have = BL; } int k = std::min(n, have); memcpy(out, fifo + (BL - have) * 2, (size_t)k * 8); have -= k; out += k * 2; n -= k; }
    }

private:
    static void kill(Dead& d) { if (d.kind == 0) delete (Clip*)d.p; else if (d.kind == 1) delete (Song*)d.p; else delete (Sample*)d.p; }
    /** Replaced data is only freed once the audio thread has moved on; samples wait until no pad can still play them. */
    void retire(void* p, int kind) {
        uint64_t now = blocks.load(); if (p) dead.push_back({p, kind, now});
        for (size_t i = 0; i < dead.size();) { auto& d = dead[i]; if (now > d.when + (d.kind == 2 ? 200u : 4u)) { kill(d); dead[i] = dead.back(); dead.pop_back(); } else i++; }
    }
    void setSlot(int i, int s) { tr[i].slot = s; uiSlot[i] = s; }
    void setQueue(int i, int s) { tr[i].queued = s; uiQueued[i] = s; }

    void noteOn(int i, int pitch, float vel) {
        Track& t = tr[i]; const float* p = tgt[i];
        if (p[T_TYPE] > .5f) { t.drums.hit(pitch, vel, p); return; }
        if (p[ARP_ON] > .5f) { for (int k = 0; k < t.nHeld; k++) if (t.held[k].pitch == pitch) { t.held[k].vel = vel; return; } if (t.nHeld < 16) { if (!t.nHeld) t.arpStep = 0; t.held[t.nHeld++] = {pitch, vel}; } return; }
        t.synth.noteOn(pitch, vel, p);
    }
    void noteOff(int i, int pitch) {
        Track& t = tr[i]; for (int k = 0; k < t.nHeld; k++) if (t.held[k].pitch == pitch) { for (int j = k + 1; j < t.nHeld; j++) t.held[j - 1] = t.held[j]; t.nHeld--; break; }
        if (tgt[i][T_TYPE] < .5f) { for (int k = 0; k < t.nArp; k++) if (t.arpNote[k] == pitch) return; t.synth.noteOff(pitch, tgt[i]); }
    }
    void seqOff(int i) { Track& t = tr[i]; for (int k = 0; k < t.nOn; k++) noteOff(i, t.on[k].pitch); t.nOn = 0; }
    void quietAll() { for (int i = 0; i < TRACKS; i++) { seqOff(i); tr[i].nHeld = 0; arpStop(i); tr[i].synth.allOff(); } }
    void freshHands() { for (auto& b : hand) for (auto& x : b) x.store(0, std::memory_order_relaxed); }

    void startPlay(int64_t from) {
        quietAll(); freshHands(); pos = from; rem = 0; playing = true; for (int i = 0; i < TRACKS; i++) { tr[i].launched = std::max<int64_t>(0, from); if (tr[i].queued != -2) { setSlot(i, tr[i].queued); setQueue(i, -2); } tr[i].nLive = 0; }
    }
    void command(const Cmd& c) {
        int i = c.track;
        switch (c.type) {
            case C_NOTE_ON: {
                noteOn(i, c.a, c.v); Track& t = tr[i];
                if (rec && playing && t.curSlot >= 0 && t.nLive < 16) t.live[t.nLive++] = {c.a, t.curSlot, (int)(t.curPos / U), pos, c.v};
                break; }
            case C_NOTE_OFF: { noteOff(i, c.a); Track& t = tr[i]; for (int k = 0; k < t.nLive; k++) if (t.live[k].pitch == c.a) { take(i, t.live[k]); t.live[k] = t.live[--t.nLive]; break; } break; }
            case C_PLAY: startPlay((int64_t)c.a * U); break;
            case C_STOP: for (int k = 0; k < TRACKS; k++) { for (int j = 0; j < tr[k].nLive; j++) take(k, tr[k].live[j]); tr[k].nLive = 0; setQueue(k, -2); tr[k].curSlot = -1; } playing = false; quietAll(); pos = 0; break;
            case C_SEEK: { bool was = playing; if (was) startPlay((int64_t)c.a * U); break; }
            case C_LAUNCH: if (!playing) { setSlot(i, c.a); if (c.v > .5f) setQueue(i, c.a); } else setQueue(i, c.a); break;
            case C_FREE: for (auto& x : hand[i]) x.store(0, std::memory_order_relaxed); break; // automation takes over again
            case C_PANIC: quietAll(); for (auto& t : tr) { t.drums.allOff(); t.synth.allOff(); } break;
        }
    }
    void take(int i, const Live& l) { taken.push({i, l.slot, l.start, (int)std::max<int64_t>(1, (pos - l.at) / U), l.pitch, l.vel}); }

    /** Plays the part [a, b) of a clip; both ends are measured from the clip's start. */
    void fire(int i, int slot, int64_t a, int64_t b, int64_t base) {
        Clip* c = clips[i][slot].load(std::memory_order_acquire); Track& t = tr[i]; if (!c || c->len <= 0) return;
        int64_t len = (int64_t)c->len * U, la = ((a % len) + len) % len, lb = la + (b - a); t.curSlot = slot; t.curPos = la; uiClip[i] = (float)((double)la / U);
        int64_t sw = (int64_t)(swing.load(std::memory_order_relaxed) * STEP * .66f * U);
        for (auto& n : c->notes) {
            if (n.start >= c->len) continue; int64_t s = (int64_t)n.start * U; if ((n.start / STEP) & 1) s += sw; if (s >= len) s -= len;
            int64_t hit = s >= la && s < lb ? s - la : s + len < lb ? s + len - la : -1; if (hit < 0) continue;
            for (int k = 0; k < t.nOn; k++) if (t.on[k].pitch == n.pitch) { noteOff(i, n.pitch); t.on[k] = t.on[--t.nOn]; break; }
            noteOn(i, n.pitch, n.vel); if (t.nOn < 48) t.on[t.nOn++] = {n.pitch, base + hit + (int64_t)std::max(1, n.len) * U - U / 8};
        }
        for (auto& l : c->lanes) {
            if (l.v.empty() || l.param < 0 || l.param >= NP) continue; double x = (double)la / U / STEP; size_t k = std::min((size_t)x, l.v.size() - 1); float v = l.v[k]; if (std::isnan(v)) continue;
            size_t k2 = (k + 1) % l.v.size(); float w = l.v[k2]; if (!stepped(l.param) && !std::isnan(w) && k2) v += (w - v) * (float)(x - (double)k); autoOn[i][l.param] = 1; if (!hand[i][l.param].load(std::memory_order_relaxed)) tgt[i][l.param] = v;
        }
    }
    static bool stepped(int id) {
        switch (id) { case A_TYPE: case A_WT: case A_OCT: case A_SEMI: case B_TYPE: case B_WT: case B_OCT: case B_SEMI: case F_TYPE: case L1_SHAPE: case L1_SYNC: case L1_DEST: case L2_SHAPE: case L2_SYNC: case L2_DEST: case MODE: case ARP_ON: case ARP_MODE: case ARP_RATE: case ARP_OCT: case T_TYPE: case MUTE: case SOLO: return true; }
        if (id >= FX0 && id < FX0 + SLOTS * 10) return (id - FX0) % 10 < 2; if (id >= DRUM0) return (id - DRUM0) % D_SIZE == D_MODEL || (id - DRUM0) % D_SIZE == D_CHOKE; return false;
    }

    void sequence(int64_t p0, int64_t p1) {
        bool sm = songMode.load(); Song* sg = song.load(std::memory_order_acquire); int64_t q = quant.load();
        for (int i = 0; i < TRACKS; i++) {
            Track& t = tr[i]; memset(autoOn[i], 0, NP); t.curSlot = -1;
            for (int k = 0; k < t.nOn;) if (t.on[k].off < p1) { noteOff(i, t.on[k].pitch); t.on[k] = t.on[--t.nOn]; } else k++;
            if (sm) { if (sg && p1 > 0) for (auto& b : sg->b[i]) { int64_t bs = (int64_t)b.start * U, be = bs + (int64_t)b.len * U, a = std::max(p0, bs), e = std::min(p1, be); if (a < e) fire(i, b.clip, a - bs + (int64_t)b.offset * U, e - bs + (int64_t)b.offset * U, a); } continue; }
            int64_t cutAt = p1;
            if (t.queued != -2) { int64_t g = (q ? q : 1) * U, edge = p0 <= 0 ? 0 : (p0 + g - 1) / g * g; if (!q) edge = std::max<int64_t>(p0, 0); if (edge < p1) cutAt = std::max(edge, p0); }
            if (t.slot >= 0 && p0 < cutAt && cutAt > t.launched) { int64_t a = std::max(p0, t.launched); fire(i, t.slot, a - t.launched, cutAt - t.launched, a); }
            if (cutAt < p1) { seqOff(i); setSlot(i, t.queued); setQueue(i, -2); t.launched = cutAt; for (auto& h : hand[i]) h.store(0, std::memory_order_relaxed); if (t.slot >= 0) fire(i, t.slot, 0, p1 - cutAt, cutAt); }
        }
    }

    void arpStop(int i) { Track& t = tr[i]; for (int k = 0; k < t.nArp; k++) t.synth.noteOff(t.arpNote[k], tgt[i]); t.nArp = 0; }
    void arp(int i, int64_t p0, int64_t p1) {
        Track& t = tr[i]; const float* p = tgt[i]; if (p[T_TYPE] > .5f) return;
        if (p[ARP_ON] < .5f) { if (t.nArp) arpStop(i); t.nHeld = 0; return; }
        if (t.nArp && p1 > t.arpOff) arpStop(i); if (!t.nHeld) return;
        int64_t r = (int64_t)(divBeats(p[ARP_RATE]) * PPQ * U + .5f); auto fl = [r](int64_t x) { return x >= 0 ? x / r : -((-x + r - 1) / r); }; if (fl(p0 - 1) == fl(p1 - 1)) return;
        arpStop(i); int idx[16]; for (int k = 0; k < t.nHeld; k++) idx[k] = k; int mode = iround(p[ARP_MODE]), oct = std::clamp(iround(p[ARP_OCT]), 1, 4), n = t.nHeld * oct; if (mode != 4) std::sort(idx, idx + t.nHeld, [&](int a, int b) { return t.held[a].pitch < t.held[b].pitch; });
        auto play = [&](int k) { auto& h = t.held[idx[k % t.nHeld]]; int nt = std::min(127, h.pitch + 12 * (k / t.nHeld)); t.synth.noteOn(nt, h.vel, p); if (t.nArp < 8) t.arpNote[t.nArp++] = nt; };
        int s = t.arpStep++;
        switch (mode) { case 0: case 4: play(s % n); break; case 1: play(n - 1 - s % n); break; case 2: { int c = n > 1 ? 2 * n - 2 : 1, k = s % c; play(k < n ? k : c - k); break; } case 3: play((int)(rng.uni() * (float)n) % n); break; default: for (int k = 0; k < std::min(8, t.nHeld); k++) play(k + t.nHeld * (s % oct)); }
        t.arpOff = p0 + (int64_t)((double)r * (.08 + .9 * p[ARP_GATE]));
    }

    void chain(Fx* fx, int b, const Clock& c, float* L, float* R, int& quiet) {
        float pk = 0; for (int i = 0; i < BL; i++) pk = std::max(pk, std::max(fabsf(L[i]), fabsf(R[i])));
        if (pk > 1e-6f) quiet = 0; else if (quiet > SR * 8 / BL) return; // nothing in and the tail has gone
        for (int s = 0; s < SLOTS; s++) { fx[s].run(eff[b] + FX0 + s * 10, tgt[b] + FX0 + s * 10, c, L, R); fxMeter[b][s] = fx[s].meter; }
        float o = 0; for (int i = 0; i < BL; i++) o = std::max(o, std::max(fabsf(L[i]), fabsf(R[i]))); quiet = o > 1e-5f ? 0 : quiet + 1;
    }
    void levels(int b, const float* L, const float* R) { for (int c = 0; c < 2; c++) { float m = peak[b][c] * .9955f; const float* x = c ? R : L; for (int i = 0; i < BL; i++) m = std::max(m, fabsf(x[i])); peak[b][c] = m; } }
    void look(const float* L, const float* R) { for (int i = 0; i < BL; i++) scope[scopeW++ & 2047] = (L[i] + R[i]) * .5f; }

    void block() {
        Cmd c; while (cmds.pop(c)) command(c);
        for (int b = 0; b < BUSES; b++) for (int k = 0; k < NP; k++) tgt[b][k] = par[b][k].load(std::memory_order_relaxed);
        float tempo = clampf(bpm.load(), 20, 300); double d = (double)tempo / 60 * PPQ * BL / SR * U + rem; int64_t dt = (int64_t)d; rem = d - (double)dt; int64_t p0 = pos, p1 = pos + dt; free_ += dt;
        if (playing) {
            sequence(p0, p1); if (metro || p0 < 0) { int64_t be = PPQ * U; auto fl = [be](int64_t x) { return x >= 0 ? x / be : -((-x + be - 1) / be); }; if (fl(p0 - 1) != fl(p1 - 1)) { int64_t n = fl(p1 - 1); clickHz = ((n % 4) + 4) % 4 == 0 ? 1760 : 1174.7f; clickEnv = 1; clickPh = 0; } }
            for (int i = 0; i < TRACKS; i++) arp(i, p0, p1); pos = p1;
            Song* s = song.load(std::memory_order_acquire); if (songMode && s) { if (s->loop && s->loopB > s->loopA && pos >= (int64_t)s->loopB * U && p0 < (int64_t)s->loopB * U) { for (int i = 0; i < TRACKS; i++) seqOff(i); pos = (int64_t)s->loopA * U + (pos - (int64_t)s->loopB * U); } else if (s->end > 0 && pos >= (int64_t)s->end * U && !s->loop) command({C_STOP, 0, 0, 0}); }
        } else { for (int i = 0; i < TRACKS; i++) { memset(autoOn[i], 0, NP); arp(i, free_ - dt, free_); } }
        uiPos = (double)pos / U; uiPlaying = playing;
        for (int b = 0; b < BUSES; b++) for (int k = 0; k < NP; k++) eff[b][k] += (tgt[b][k] - eff[b][k]) * .16f;
        Clock ck{(double)(playing ? pos : free_) / U / PPQ, tempo, playing};

        alignas(16) float mix[3][2][BL] = {}, L[BL], R[BL]; bool solo = false; for (int i = 0; i < TRACKS; i++) solo |= tgt[i][SOLO] > .5f; int only = stem, sc = scopeTrack;
        for (int i = 0; i < TRACKS; i++) {
            Track& t = tr[i]; const float* p = eff[i]; memset(L, 0, sizeof L); memset(R, 0, sizeof R);
            if (!t.synth.idle()) t.synth.render(p, tgt[i], ck.beat, tempo, L, R); if (!t.drums.idle()) t.drums.render(p, tgt[i], L, R);
            chain(t.fx, i, ck, L, R, t.quiet); bool on = only >= 0 ? i == only : tgt[i][MUTE] < .5f && (!solo || tgt[i][SOLO] > .5f); strip(i, on, L, R); levels(i, L, R); if (sc == i) look(L, R);
            float sa = p[SEND_A] * p[SEND_A], sb = p[SEND_B] * p[SEND_B]; for (int k = 0; k < BL; k++) { mix[0][0][k] += L[k]; mix[0][1][k] += R[k]; mix[1][0][k] += L[k] * sa; mix[1][1][k] += R[k] * sa; mix[2][0][k] += L[k] * sb; mix[2][1][k] += R[k] * sb; }
        }
        for (int r = 1; r < 3; r++) { int b = MASTER + r; float *l = mix[r][0], *q = mix[r][1]; chain(bus[b].fx, b, ck, l, q, bus[b].quiet); strip(b, tgt[b][MUTE] < .5f, l, q); levels(b, l, q); if (sc == b) look(l, q); for (int k = 0; k < BL; k++) { mix[0][0][k] += l[k]; mix[0][1][k] += q[k]; } }
        master(ck, mix[0][0], mix[0][1], only >= 0); levels(MASTER, mix[0][0], mix[0][1]); if (sc == MASTER) look(mix[0][0], mix[0][1]);
        for (int k = 0; k < BL; k++) {
            float cl = 0; if (clickEnv > 1e-4f) { clickPh += clickHz / SR; cl = fsin(clickPh) * clickEnv * .25f; clickEnv *= .9985f; }
            fifo[k * 2] = clampf(mix[0][0][k] + cl, -1, 1); fifo[k * 2 + 1] = clampf(mix[0][1][k] + cl, -1, 1);
        }
        blocks.fetch_add(1);
    }
    void strip(int b, bool on, float* L, float* R) {
        const float* p = eff[b]; Bus& u = bus[b]; float g = on ? faderGain(p[VOL]) : 0, a = g * std::min(1.f, 1 - p[PAN]), d = g * std::min(1.f, 1 + p[PAN]), x = (a - u.gl) / BL, y = (d - u.gr) / BL;
        for (int i = 0; i < BL; i++) { u.gl += x; u.gr += y; L[i] *= u.gl; R[i] *= u.gr; }
    }
    void master(const Clock& ck, float* L, float* R, bool raw) {
        const float* p = eff[MASTER]; const float* t = tgt[MASTER]; if (raw) return;
        chain(bus[MASTER].fx, MASTER, ck, L, R, bus[MASTER].quiet); if (t[T_ON] > .5f) tape.run(p, iround(t[T_SPEED]), tapeMem, L, R); strip(MASTER, true, L, R);
        // tape stop: playback slows down inside a recording of the last seconds, then returns to the live sound
        bool st = tapeStop; float rate = 1 / (SR * (.15f + t[T_STOPTIME] * t[T_STOPTIME] * 2.2f));
        for (int i = 0; i < BL; i++) {
            stopMem.put(L[i], R[i]); if (st) { stopMix = std::min(1.f, stopMix + .004f); stopRate = std::max(0.f, stopRate - rate); stopAt += 1 - stopRate; if (stopAt > Mem::N - 8) stopAt = Mem::N - 8; } else { stopMix = std::max(0.f, stopMix - .0015f); if (stopMix == 0) { stopRate = 1; stopAt = 0; } else stopAt += 1 - stopRate; if (stopAt > Mem::N - 8) stopAt = Mem::N - 8; }
            if (stopMix > 0) { float f = std::min(1.f, stopRate * 6), a = Mem::at(stopMem.l.get(), stopMem.w, (float)stopAt) * f, b = Mem::at(stopMem.r.get(), stopMem.w, (float)stopAt) * f; L[i] += (a - L[i]) * stopMix; R[i] += (b - R[i]) * stopMix; }
        }
        if (t[LIM_ON] > .5f) { // look-ahead limiter: the gain falls before a peak arrives
            constexpr int LA = 64; float g = dbGain(p[LIM_GAIN] * 18), lo = 1; static const float re = Pole::coef(4), at = 1 - expf(-5.f / LA);
            for (int i = 0; i < BL; i++) { float a = L[i] * g, b = R[i] * g; limMem.put(a, b); float m = std::max(fabsf(a), fabsf(b)), want = m > .96f ? .96f / m : 1; limHold = want < limWant ? LA : limHold - 1; if (want < limWant || limHold <= 0) limWant = want; limEnv += (limWant - limEnv) * (limWant < limEnv ? at : re); uint32_t k = (limMem.w - LA) & Mem::MASK; L[i] = clampf(limMem.l[k] * limEnv, -.985f, .985f); R[i] = clampf(limMem.r[k] * limEnv, -.985f, .985f); lo = std::min(lo, limEnv); }
            reduction = -20 * log10f(lo);
        } else reduction = 0;
    }
    float limWant = 1; int limHold = 0;
};
