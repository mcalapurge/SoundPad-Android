package app.soundpad

import android.graphics.Color
import kotlin.math.*

/** Sixteen big pads for fingers or buttons, and a surface that bends two values at once. */
class PadsPage(ui: Ui) : Page("PADS", ui) {
    inner class Pad(val i: Int, x: Float, y: Float, w: Float, h: Float) : Ctl("pad$i", x, y, w, h) {
        override fun draw(g: Gfx, ui: Ui, focus: Boolean) {
            val c = ui.color(s.track); val drum = s.t.drum; val on = s.isDown(i); val fl = if (drum) s.live.flash(i) else 0f; val n = if (drum) emptyList() else s.padNotes(i); val root = !drum && !s.t.chords && n[0] % 12 == s.p.root
            g.box(x, y, w, h, if (on) c else Ink.mix(if (root) Ink.mix(Ink.RAISED, c, .28f) else Ink.RAISED, c, fl * .8f), 10f); g.box(x + 10, y + h - 12, w - 20, 4f, if (drum && s.pad == i) Color.WHITE else Ink.fade(c, .7f), 2f); val tc = if (on || fl > .5f) Ink.DARK else Ink.TEXT
            if (drum) { val m = s.t.v[P.drum(i, 0)].roundToInt(); g.text(s.t.samples[i]?.takeIf { m == Params.SAMPLE }?.removeSuffix(".wav") ?: Params.MODELS[m], cx, cy, 24f, tc, 0, true, w - 16) } else if (s.t.chords) { val ch = Chord(i % 8, if (i < 8) 0 else 1); g.text(Theory.chordName(ch, s.p.root, s.p.sc), cx, cy - 8, 32f, tc, 0, true, w - 12); g.text(Theory.roman(ch, s.p.sc), cx, cy + 26, 21f, if (on) Ink.DARK else Ink.DIM, 0) } else g.text(Theory.name(n[0]), cx, cy, 32f, tc, 0, true)
            if (i < Input.PADS_ON) g.text(Input.label(ui.input.playKey(i)), x + 12, y + 20, 17f, if (on) Ink.DARK else if (ui.playMode) Ink.YELLOW else Ink.DIM); ring(g, ui, focus, 12f)
        }
        override fun down(ui: Ui, px: Float, py: Float, id: Int) = s.padDown(id, i, (.55f + .45f * (1 - (py - y) / h)).coerceIn(.3f, 1f))
        override fun up(ui: Ui, px: Float, py: Float, id: Int, inside: Boolean) = s.padUp(id)
        override fun press(ui: Ui) { if (s.t.drum) { s.pad = i; s.blip(listOf(i), s.velocity / 127f) } else s.blip(s.padNotes(i), s.velocity / 127f, 350); ui.relayout() }
        override fun hints(ui: Ui) = "A  play    SELECT  play mode, for all pads at once"
    }
    /** Left-right moves one value, up-down another. */
    inner class Xy(x: Float, y: Float, w: Float, h: Float, val a: Int, val b: Int) : Ctl("xy", x, y, w, h) {
        override val turns = true
        override fun draw(g: Gfx, ui: Ui, focus: Boolean) { dark(x, y, w, h); val p = s.spec(s.track, a); val q = s.spec(s.track, b); val px = x + 14 + (w - 28) * p.norm(s.shown(s.track, a)); val py = y + h - 14 - (h - 28) * q.norm(s.shown(s.track, b)); g.line(px, y + 4, px, y + h - 4, Ink.LINE); g.line(x + 4, py, x + w - 4, py, Ink.LINE); g.dot(px, py, 15f, ui.color(s.track)); g.text("${p.name}  ${p.text(s.shown(s.track, a))}", x + 14, y + h - 20, 20f, Ink.DIM); g.text("${q.name}  ${q.text(s.shown(s.track, b))}", x + 14, y + 20, 20f, Ink.DIM); ring(g, ui, focus) }
        override fun down(ui: Ui, px: Float, py: Float, id: Int) = move(ui, px, py, id)
        override fun move(ui: Ui, px: Float, py: Float, id: Int) { val p = s.spec(s.track, a); val q = s.spec(s.track, b); s.set(s.track, a, p.min + ((px - x - 14) / (w - 28)).coerceIn(0f, 1f) * (p.max - p.min)); s.set(s.track, b, q.min + ((y + h - 14 - py) / (h - 28)).coerceIn(0f, 1f) * (q.max - q.min)) }
        override fun up(ui: Ui, px: Float, py: Float, id: Int, inside: Boolean) {}
        override fun turn(ui: Ui, d: Float) { val k = if (ui.fine) b else a; val p = s.spec(s.track, k); s.set(s.track, k, s.get(s.track, k) + d * (p.max - p.min) / 50) }
        override fun hints(ui: Ui) = "R-stick  ${s.spec(s.track, a).name}    Y + R-stick  ${s.spec(s.track, b).name}"
    }
    private var seen = -1
    override fun build() {
        seen = s.pad; val pw = 186f; val ph = 176f; for (i in 0 until 16) add(Pad(i, 8 + i % 4 * pw, 200 + (3 - i / 4) * ph, pw - 8, ph - 8)); val x = 760f; val w = 512f; val t = s.track
        if (s.t.drum) {
            add(Button("kit", x, 200f, 250f, 56f, { s.t.preset.ifEmpty { "Kit..." } }) { kits(ui) }); add(Button("smp", x + 262, 200f, 250f, 56f, { "Load sample..." }) { samples(ui) }); var k = 0; for (i in listOf(P.D_TUNE, P.D_DECAY, P.D_TONE, P.D_SNAP, P.D_DRIVE, P.D_LEVEL, P.D_PAN, P.D_FILTER)) { add(Param(t, P.drum(s.pad, i), x + k % 4 * 128, 310f + k / 4 * 138, 128f, 134f)); k++ }; add(Xy(x, 600f, w, 300f, P.drum(s.pad, P.D_TUNE), P.drum(s.pad, P.D_DECAY)))
        } else {
            add(Button("pre", x, 200f, 250f, 56f, { s.t.preset.ifEmpty { "Sound..." } }) { presets(ui) }); add(Button("chords", x + 262, 200f, 250f, 56f, { if (s.t.chords) "Chord pads" else "Note pads" }, { s.t.chords }) { s.t.chords = !s.t.chords; s.allUp() })
            add(Field("root", x, 268f, 122f, 56f, "Key", { Theory.NAMES[s.p.root] }) { s.mark("key"); s.p.root = Math.floorMod(s.p.root + it.roundToInt(), 12) }); add(Field("scale", x + 130, 268f, 250f, 56f, "", { s.p.sc.name }, open = { ui.menu("Scale", Theory.SCALES.map { it.name }, s.p.scale) { s.mark(); s.p.scale = it } }) { s.mark("key"); s.p.scale = Math.floorMod(s.p.scale + it.roundToInt(), Theory.SCALES.size) }); add(Button("lock", x + 388, 268f, 124f, 56f, { "Lock" }, { s.p.lock }, Ink.GREEN) { s.mark(); s.p.lock = !s.p.lock })
            add(Field("oct", x, 336f, 250f, 56f, "Octave", { "${s.t.octave}" }) { s.t.octave = (s.t.octave + it.roundToInt()).coerceIn(0, 7) }); add(Field("vel", x + 262, 336f, 250f, 56f, "Button vel", { "${s.velocity}" }) { s.velocity = s.velocity + it.roundToInt() * 5 })
            for ((k, i) in listOf(P.ARP_ON, P.ARP_MODE, P.ARP_RATE, P.ARP_OCT).withIndex()) add(Param(t, i, x + k * 128, 404f, 128f, 104f)); add(Xy(x, 524f, w, 376f, P.CUT, P.RES))
        }
    }
    override fun back() { if (s.t.drum && seen != s.pad) ui.relayout(); g.panel(752f, 192f, 524f, 718f); if (s.t.drum) g.text("Pad ${s.pad + 1}:  ${Params.MODELS[s.t.v[P.drum(s.pad, 0)].roundToInt()]}", 764f, 284f, 23f, bold = true) }
    companion object {
        fun presets(ui: Ui) { val l = Presets.SYNTH; ui.menu("Sound for ${ui.s.t.name}", l.map { "${it.group}:  ${it.name}" }, l.indexOfFirst { it.name == ui.s.t.preset }) { ui.s.preset(ui.s.track, l[it]); ui.s.blip(listOf((ui.s.t.octave + 1) * 12 + ui.s.p.root), .8f, 500) } }
        fun kits(ui: Ui) { val l = Presets.KITS; ui.menu("Drum kit", l.map { it.name }, l.indexOfFirst { it.name == ui.s.t.preset }) { ui.s.preset(ui.s.track, l[it]) } }
        fun samples(ui: Ui) { val l = ui.s.samples.names(); ui.menu("Pad ${ui.s.pad + 1}: sample", listOf("Import a file...", "Back to a drum sound") + l.map { it.removeSuffix(".wav") }, l.indexOf(ui.s.t.samples[ui.s.pad] ?: "") .let { if (it < 0) -1 else it + 2 }) { when (it) { 0 -> ui.onImport(ui.s.pad); 1 -> { ui.s.setSample(ui.s.pad, null); ui.s.set(ui.s.track, P.drum(ui.s.pad, 0), Params.KIT[ui.s.pad].first.toFloat()) } else -> { ui.s.setSample(ui.s.pad, l[it - 2]); ui.s.blip(listOf(ui.s.pad)) } } } }
    }
}

/** The instrument of a track: the synth in three parts, or the drum pads. */
class SoundPage(ui: Ui) : Page("SOUND", ui) {
    private var tab = 0; private var seen = -1; private val t get() = s.track; private val wave = FloatArray(128)
    private fun row(y: Float, x: Float, w: Float, ids: List<Int>, h: Float = 134f, labels: Map<Int, String> = emptyMap()) { val c = w / ids.size; ids.forEachIndexed { i, id -> if (id >= 0) add(Param(t, id, x + i * c, y, c, h, labels[id])) } }
    override fun build() {
        seen = s.pad; val drum = s.t.drum
        add(Button("type", 8f, 198f, 150f, 52f, { if (drum) "Drums" else "Synth" }, { true }, ui.color(t)) { ui.menu("This track plays", listOf("Synth", "Drums"), if (drum) 1 else 0) { if (it != (if (drum) 1 else 0)) { s.mark(); s.t.v[P.T_TYPE] = it.toFloat(); s.t.preset = ""; s.pushValues(t) } } })
        add(Button("preset", 166f, 198f, 330f, 52f, { s.t.preset.ifEmpty { "Choose a sound..." } }) { if (drum) PadsPage.kits(ui) else PadsPage.presets(ui) })
        if (drum) { drums(); return }
        listOf("Oscillators", "Filter + Envelopes", "LFO + Arp").forEachIndexed { i, n -> add(Button("tab$i", 510f + i * 254, 198f, 248f, 52f, { n }, { tab == i }) { tab = i; ui.relayout() }) }
        when (tab) {
            0 -> { for (k in 0..1) { val o = if (k == 0) P.A else P.B; val x = 8f + k * 634; val wv = s.t.v[o].roundToInt(); add(Param(t, o, x + 130, 262f, 230f, 84f, "Wave")); if (wv == Params.TABLE) add(Param(t, o + 1, x + 366, 262f, 252f, 84f, "Table")); row(486f, x + 4, 622f, (2..7).map { o + it }, 138f, listOf(P.SHAPE, P.SPREAD).mapNotNull { i -> Params.oscName(wv, i)?.let { o + i to it } }.toMap()) }; row(706f, 16f, 1248f, listOf(P.SUB, P.NOISE, P.FM, P.RING, P.DRIFT, P.WIDTH, P.GLIDE, P.MODE, P.GAIN), 150f) }
            1 -> { add(Param(t, P.F_TYPE, 130f, 262f, 250f, 84f, "Model")); row(452f, 12f, 1256f, listOf(P.CUT, P.RES, P.F_DRIVE, P.F_ENV, P.F_KEY, P.VEL_FIL, P.HP_CUT, P.HP_RES), 138f); row(764f, 12f, 620f, (26..29).toList(), 138f); row(764f, 648f, 620f, (30..33).toList(), 138f) }
            else -> { for (k in 0..1) { val l = if (k == 0) P.L1 else P.L2; val x = 8f + k * 634; row(304f, x + 4, 622f, listOf(l, l + 4, l + 2), 92f); row(404f, x + 4, 622f, listOf(l + 1, l + 3), 138f) }; row(620f, 12f, 620f, listOf(P.ENV_POS, P.ENV_PITCH, P.VEL_AMP), 138f); row(604f, 646f, 622f, listOf(P.ARP_ON, P.ARP_MODE, P.ARP_RATE), 104f); row(716f, 646f, 622f, listOf(P.ARP_OCT, P.ARP_GATE), 138f) }
        }
    }
    private fun drums() {
        for (i in 0 until 16) add(object : Ctl("dp$i", 12 + i % 4 * 142f, 270 + (3 - i / 4) * 158f, 136f, 150f) {
            override fun draw(g: Gfx, ui: Ui, focus: Boolean) { val sel = s.pad == i; val c = ui.color(t); g.box(x, y, w, h, Ink.mix(if (sel) Ink.mix(Ink.RAISED, c, .45f) else Ink.RAISED, c, s.live.flash(i) * .7f), 8f); if (sel) g.frame(x, y, w, h, c, 3f, 8f); g.text("${i + 1}", x + 12, y + 20, 18f, Ink.DIM); val m = s.t.v[P.drum(i, 0)].roundToInt(); g.text(s.t.samples[i]?.takeIf { m == Params.SAMPLE }?.removeSuffix(".wav") ?: Params.MODELS[m], cx, cy, 21f, Ink.TEXT, 0, true, w - 12); ring(g, ui, focus, 10f) }
            override fun down(ui: Ui, px: Float, py: Float, id: Int) { s.padDown(id, i); ui.relayout() }; override fun up(ui: Ui, px: Float, py: Float, id: Int, inside: Boolean) = s.padUp(id); override fun press(ui: Ui) { s.pad = i; s.blip(listOf(i)); ui.relayout() } })
        val p = s.pad; fun q(i: Int) = P.drum(p, i)
        add(Param(t, q(0), 610f, 320f, 320f, 96f, "Sound")); add(Param(t, q(9), 940f, 320f, 150f, 96f, "Choke group")); add(Button("load", 1100f, 356f, 164f, 52f, { "Sample..." }) { PadsPage.samples(ui) })
        row(440f, 604f, 664f, listOf(q(1), q(2), q(3), q(4)), 150f); row(606f, 604f, 664f, listOf(q(5), q(8), q(7), q(6)), 150f); add(Button("hear", 616f, 790f, 200f, 64f, { "Play" }, color = Ink.GREEN) { s.blip(listOf(p), s.velocity / 127f) }); add(Button("steps", 826f, 790f, 200f, 64f, { "Steps..." }) { ui.goto("NOTES") }); add(Button("rst", 1036f, 790f, 228f, 64f, { "Reset pad" }) { s.mark(); val d = Params.defaults(0); for (i in 0..9) s.t.v[q(i)] = d[q(i)]; s.pushValues(t) })
    }
    override fun back() {
        if (s.t.drum) { if (seen != s.pad) ui.relayout(); g.panel(602f, 262f, 670f, 644f, "Pad ${s.pad + 1}", ui.color(t)); return }; val c = ui.color(t); fun v(i: Int) = s.shown(t, i)
        when (tab) {
            0 -> { for (k in 0..1) { val o = if (k == 0) P.A else P.B; val x = 8f + k * 634; g.panel(x, 258f, 630f, 376f, "Osc ${"AB"[k]}", c); dark(x + 12, 354f, 606f, 122f); scopeWave(v(o).roundToInt(), v(o + 1).roundToInt(), v(o + 2), v(o + 3), x + 18, 360f, 594f, 110f, if (v(o + 7) > .01f) c else Ink.FAINT) }; g.panel(8f, 642f, 1264f, 264f, "Mix + Voice", c) }
            1 -> { g.panel(8f, 258f, 1264f, 342f, "Filter", c); curve(394f, 266f, 866f, 176f, v(P.F_TYPE).roundToInt(), v(P.CUT), v(P.RES), v(P.HP_CUT), v(P.HP_RES), c); for (k in 0..1) { val x = 8f + k * 636; val a = if (k == 0) 26 else 30; g.panel(x, 608f, 628f, 300f, if (k == 0) "Amp envelope" else "Filter envelope", c); env(x + 12, 648f, 604f, 110f, v(a), v(a + 1), v(a + 2), v(a + 3), c) } }
            else -> { for (k in 0..1) g.panel(8f + k * 634, 258f, 630f, 296f, "LFO ${k + 1}", c); g.panel(8f, 562f, 630f, 346f, "Modulation", c); g.panel(642f, 562f, 630f, 346f, "Arpeggiator", c); g.text("Env = filter envelope. Shape sweeps the wavetable or super saw.", 28f, 800f, 19f, Ink.DIM, max = 590f); g.text("Hold keys or let a clip hold them; the arpeggio follows the tempo.", 660f, 880f, 19f, Ink.DIM, max = 590f) }
        }
    }
    private fun scopeWave(type: Int, table: Int, sh: Float, sp: Float, x: Float, y: Float, w: Float, h: Float, c: Int) {
        if (type == Params.TABLE) { for (k in 4 downTo 1) { Native.wave(table, (sh + k * .12f).coerceAtMost(1f), wave); g.path.rewind(); for (i in wave.indices) { val px = x + w * i / wave.size + k * 3; val py = y + h / 2 - wave[i] * h * .36f - k * 4; if (i == 0) g.path.moveTo(px, py) else g.path.lineTo(px, py) }; g.stroke(Ink.fade(c, .32f - k * .06f), 2f) }; Native.wave(table, sh, wave) }
        else for (i in wave.indices) { val p = i * 2f / wave.size % 1; wave[i] = when (type) { 0 -> 2 * p - 1; 1 -> if (p < .5f + sh * .46f) 1f else -1f; 2 -> 1 - 4 * abs(p - .5f); 3 -> sin(6.2832f * (p + sh * .6f * sin(6.2832f * p))); else -> { var q = 0f; val o = floatArrayOf(0f, -.11f, .107f, -.063f, .062f, -.02f, .02f); for (j in 0..6) q += (2 * ((p * (1 + o[j] * sh) + j * .137f * sh) % 1) - 1) * if (j == 0) 1 - sp * .5f else sp * .6f; q * .42f } } }
        g.path.rewind(); for (i in wave.indices) { val px = x + w * i / (wave.size - 1); val py = y + h / 2 - wave[i].coerceIn(-1.3f, 1.3f) * h * .36f; if (i == 0) g.path.moveTo(px, py) else g.path.lineTo(px, py) }; g.stroke(c, 3.5f)
    }
    /** An outline of what the filter lets through, 20 Hz to 20 kHz. */
    private fun curve(x: Float, y: Float, w: Float, h: Float, type: Int, cut: Float, res: Float, hp: Float, hr: Float, c: Int) {
        dark(x, y, w, h); for (f in listOf(100f, 1000f, 10000f)) { val px = x + w * log10(f / 20) / 3; g.line(px, y + 2, px, y + h - 2, 0xFF2A2A2A.toInt()); g.text(if (f < 1000) "100" else if (f < 10000) "1k" else "10k", px + 5, y + h - 12, 16f, Ink.FAINT) }
        fun sv(r: Float, k: Float, kind: Int): Float { val d = sqrt((1 - r * r).pow(2) + (k * r).pow(2)); return when (kind) { 0 -> 1 / d; 1 -> r * r / d; 2 -> k * r / d; else -> abs(1 - r * r) / d } }; val fc = 20 * 1000f.pow(cut); val hc = 20 * 1000f.pow(hp * .85f); val k = 2 - 1.9f * sqrt(res)
        g.path.rewind(); for (i in 0..120) { val f = 20 * 1000f.pow(i / 120f); val r = f / fc; var m = when (type) { 0, 7 -> sv(r, k, 0); 1, 6, 8, 11 -> sv(r, k, 0) * sv(r, 1.3f, 0); 2 -> sv(r, k, 1); 3, 10 -> sv(r, k, 1) * sv(r, 1.3f, 1); 4, 9 -> sv(r, max(k, .3f), 2); else -> sv(r, k, 3) }; if (type == 6 || type == 11) m *= 1 - res * .35f; if (hp > .002f) m *= sv(f / hc, 2 - 1.9f * sqrt(hr), 1); val db = 20 * log10(m + 1e-4f); val py = (y + h * .42f - db * h / 62).coerceIn(y + 4, y + h - 3); val px = x + 2 + (w - 4) * i / 120; if (i == 0) g.path.moveTo(px, py) else g.path.lineTo(px, py) }
        g.stroke(c, 3.5f); g.path.lineTo(x + w - 2, y + h - 2); g.path.lineTo(x + 2, y + h - 2); g.path.close(); g.fill(Ink.fade(c, .15f))
    }
    private fun env(x: Float, y: Float, w: Float, h: Float, a: Float, d: Float, su: Float, r: Float, c: Int) { dark(x, y, w, h); val b = y + h - 8; val t = y + 10; val q = (w - 24) / 3.4f; val x1 = x + 12 + a * q; val x2 = x1 + d * q; val x3 = x2 + q * .4f; val sy = b - (b - t) * su; g.path.rewind(); g.path.moveTo(x + 12, b); g.path.quadTo(x + 12 + (x1 - x - 12) * .3f, t + (b - t) * .2f, x1, t); g.path.quadTo(x1 + (x2 - x1) * .25f, sy + (t - sy) * .15f, x2, sy); g.path.lineTo(x3, sy); g.path.quadTo(x3 + r * q * .25f, b + (sy - b) * .15f, x3 + r * q, b); g.stroke(c, 3.5f); for ((px, py) in listOf(x1 to t, x2 to sy, x3 to sy)) g.dot(px, py, 6f, Ink.TEXT) }
}

/** Four effects in a row on any track, return or the master. */
class FxPage(ui: Ui) : Page("FX", ui) {
    override val tracks = 2
    override fun build() {
        val b = s.bus; for (k in 0 until SLOTS) { val x = 8f + k % 2 * 634; val y = 196f + k / 2 * 358; val type = s.get(b, P.fx(k, 0)).roundToInt()
            add(object : Button("fx$k", x + 54, y + 8, 300f, 54f, { Params.FX[s.get(b, P.fx(k, 0)).roundToInt()] }, go = { ui.menu("Effect ${k + 1} on ${s.p.busName(b)}", Params.FX, s.get(b, P.fx(k, 0)).roundToInt()) { s.set(b, P.fx(k, 0), it.toFloat()) } }, onAlt = { s.set(b, P.fx(k, 0), 0f) }) { override fun hints(ui: Ui) = "A  choose an effect    X  remove" })
            if (type == 0) continue; add(Button("on$k", x + 362, y + 8, 84f, 54f, { if (s.get(b, P.fx(k, 1)) > .5f) "On" else "Off" }, { s.get(b, P.fx(k, 1)) > .5f }) { s.set(b, P.fx(k, 1), 1 - s.get(b, P.fx(k, 1))) })
            add(Button("up$k", x + 454, y + 8, 78f, 54f, { "<" }) { swap(b, k, k - 1) }); add(Button("dn$k", x + 540, y + 8, 78f, 54f, { ">" }) { swap(b, k, k + 1) })
            Params.fx[type].forEachIndexed { i, _ -> add(Param(b, P.fx(k, 2 + i), x + 8 + i % 4 * 154, y + 72 + i / 4 * 138, 152f, 134f, color = ui.color(b), key = "f$k.$i")) } }
    }
    private fun swap(b: Int, i: Int, j: Int) { if (j !in 0 until SLOTS) return; s.mark(); val v = s.p.v(b); for (k in 0..9) { val t = v[P.fx(i, k)]; v[P.fx(i, k)] = v[P.fx(j, k)]; v[P.fx(j, k)] = t }; if (b < TRACKS) for (q in 0 until SCENES) { val c = s.p.tracks[b].clips[q] ?: continue; val l = c.lanes.toMap(); c.lanes.clear(); for ((id, a) in l) { val sl = (id - P.FX) / 10; c.lanes[if (id !in P.FX until P.FX + 40) id else if (sl == i) id + (j - i) * 10 else if (sl == j) id + (i - j) * 10 else id] = a }; s.pushClip(b, q) }; s.pushValues(b); focus = (if (j > i) "dn" else "up") + j }
    override fun back() { val c = ui.color(s.bus); for (k in 0 until SLOTS) { val x = 8f + k % 2 * 634; val y = 196f + k / 2 * 358; g.panel(x, y, 630f, 352f); g.dot(x + 28, y + 35, 16f, if (s.get(s.bus, P.fx(k, 0)) > 0) c else Ink.LINE); g.text("${k + 1}", x + 28, y + 35, 20f, Ink.DARK, 0, true); val m = s.live.fx(k); if (m > .01f) g.box(x + 8, y + 64, 614 * m.coerceIn(0f, 1f), 4f, Ink.YELLOW, 1f); if (s.get(s.bus, P.fx(k, 0)) == 0f) g.text("Sound passes from 1 to 4. Choose an effect.", x + 315, y + 200, 21f, Ink.FAINT, 0) } }
}
