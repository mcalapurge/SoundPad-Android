package app.soundpad

import android.graphics.Color
import kotlin.math.*

class Fader(b: Int, x: Float, y: Float, w: Float, h: Float) : Param(b, P.VOL, x, y, w, h, key = "vol$b") {
    private var ly = 0f
    private fun yOf(v: Float) = y + 20 + (h - 62) * (1 - v)
    override fun down(ui: Ui, px: Float, py: Float, id: Int) { super.down(ui, px, py, id); ly = py }
    override fun move(ui: Ui, px: Float, py: Float, id: Int) { ui.s.set(b, this.id, ui.s.get(b, this.id) + (ly - py) / (h - 62) / if (ui.fine) 6 else 1); ly = py }
    override fun draw(g: Gfx, ui: Ui, focus: Boolean) {
        val v = ui.s.shown(b, id); val hh = h - 62; val fx = x + w * .32f; g.box(fx - 3, y + 20, 6f, hh, Ink.WELL, 2f); for (d in listOf(6f, 0f, -6f, -12f, -24f, -40f)) { val q = (10f.pow(d / 20) / 2).pow(1 / 3f); g.line(fx - 16, yOf(q), fx - 8, yOf(q), if (d == 0f) Ink.TEXT else Ink.FAINT, 2f) }
        for (k in 0..1) { val m = ui.s.live.peak(b, k); val mx = x + w * .62f + k * 16; g.box(mx, y + 20, 13f, hh, Ink.WELL, 2f); val n = ui.level(m) * hh; val hot = hh * ui.level(.5f); g.box(mx, y + 20 + hh - min(n, hot), 13f, min(n, hot), Ink.GREEN, 1f); if (n > hot) g.box(mx, y + 20 + hh - n, 13f, n - hot, if (m > .97f) Ink.RED else Ink.YELLOW, 1f) }
        val ky = yOf(v); g.box(fx - 24, ky - 15, 48f, 30f, if (focus || ui.touching(this)) 0xFFEDEDED.toInt() else 0xFFB4B4B4.toInt(), 4f); g.box(fx - 24, ky - 1.5f, 48f, 3f, Ink.DARK, 0f); g.text(ui.s.spec(b, id).text(v), cx, y + h - 20, 19f, if (focus) Ink.ORANGE else Ink.TEXT, 0, max = w); ring(g, ui, focus)
    }
}

/** Channel strips for all tracks, both returns and the master. */
class MixerPage(ui: Ui) : Page("MIXER", ui) {
    override val tracks = 0; private val w = 1268f / BUSES; private fun bus(i: Int) = if (i < 8) i else if (i == 8) RET_A else if (i == 9) RET_B else MASTER
    override fun build() {
        for (i in 0 until BUSES) { val b = bus(i); val x = 6 + i * w; add(object : Button("n$b", x + 2, 142f, w - 4, 52f, { s.p.busName(b) }, { s.bus == b }, ui.color(b), 20f, go = { if (s.bus == b) ui.goto("FX") else s.bus = b }) { override fun hints(ui: Ui) = "A  select, again for its effects" })
            if (b < TRACKS) { add(Param(b, P.SEND_A, x, 202f, w, 124f, color = Ink.ORANGE)); add(Param(b, P.SEND_B, x, 330f, w, 124f, color = Ink.ORANGE)) }; if (b != MASTER) add(Param(b, P.PAN, x, 458f, w, 124f)); add(Fader(b, x + 2, 588f, w - 4, 262f))
            if (b < TRACKS) { add(Button("m$b", x + 4, 856f, w / 2 - 6, 50f, { "M" }, { s.get(b, P.MUTE) > .5f }, Ink.YELLOW) { s.set(b, P.MUTE, 1 - s.get(b, P.MUTE)) }); add(Button("s$b", x + w / 2 + 2, 856f, w / 2 - 6, 50f, { "S" }, { s.get(b, P.SOLO) > .5f }, Ink.BLUE) { s.set(b, P.SOLO, 1 - s.get(b, P.SOLO)) }) } else if (b != MASTER) add(Button("m$b", x + 4, 856f, w - 8, 50f, { "Mute" }, { s.get(b, P.MUTE) > .5f }, Ink.YELLOW) { s.set(b, P.MUTE, 1 - s.get(b, P.MUTE)) }) else { add(Param(b, P.LIM_GAIN, x, 202f, w, 124f)); add(Param(b, P.LIM_ON, x, 330f, w, 100f)); add(Param(b, P.T_ON, x, 458f, w, 100f)) } }
    }
    override fun back() { for (i in 0 until BUSES) { val x = 6 + i * w; g.box(x + 1, 138f, w - 2, 774f, if (s.bus == bus(i)) 0xFF333333.toInt() else Ink.PANEL); if (i == 8 || i == 10) g.line(x - .5f, 140f, x - .5f, 910f, Ink.FAINT) }; val r = s.live.reduction; if (r > .2f) g.text("limit %.1f".format(-r), 6 + 10.5f * w, 880f, 19f, Ink.YELLOW, 0) }
}

/** The tape machine on the master, with a button that stops the reels. */
class TapePage(ui: Ui) : Page("TAPE", ui) {
    override val tracks = 0; private var turn = 0f; private var speed = 0f; private var last = 0L; private var stopping = false
    private fun stop(on: Boolean) { stopping = on; s.tapeStop(on) }
    override fun build() {
        add(Button("on", 20f, 156f, 180f, 60f, { if (s.get(MASTER, P.T_ON) > .5f) "Tape on" else "Tape off" }, { s.get(MASTER, P.T_ON) > .5f }) { s.set(MASTER, P.T_ON, 1 - s.get(MASTER, P.T_ON)) }); add(Param(MASTER, P.T_SPEED, 20f, 226f, 180f, 92f))
        for ((i, n) in listOf("Clean 30", "Warm 15", "Worn 7.5", "Cassette", "Ruined").withIndex()) add(Button("m$i", 20f, 332f + i * 54, 180f, 48f, { n }, size = 20f) { s.mark(); val v = listOf(floatArrayOf(.2f, .6f, .04f, .03f, .04f, .05f, 2f, 1f), floatArrayOf(.4f, .5f, .14f, .1f, .1f, .18f, 1f, 1f), floatArrayOf(.55f, .4f, .34f, .28f, .28f, .45f, 0f, 1f), floatArrayOf(.6f, .3f, .4f, .42f, .42f, .6f, 0f, 1f), floatArrayOf(.8f, .15f, .72f, .6f, .6f, .9f, 0f, 1f))[i]; v.copyInto(s.p.v(MASTER)); s.p.v(MASTER)[P.T_ON] = 1f; s.pushValues(MASTER) })
        add(object : Button("stop", 1060f, 156f, 200f, 150f, { if (stopping) "STOPPING" else "TAPE STOP" }, { stopping }, Ink.RED, 25f, go = { stop(!stopping) }) { override fun down(ui: Ui, px: Float, py: Float, id: Int) = stop(true); override fun up(ui: Ui, px: Float, py: Float, id: Int, inside: Boolean) = stop(false); override fun hints(ui: Ui) = "A  stop the reels, again to let them run. By touch: hold" })
        add(Param(MASTER, P.T_STOP, 1060f, 316f, 200f, 134f)); add(Param(MASTER, P.LIM_ON, 1060f, 456f, 200f, 92f))
        val ids = listOf(P.T_DRIVE, P.T_BIAS, P.T_WOW, P.T_FLUTTER, P.T_HISS, P.T_AGE, P.T_MIX, P.LIM_GAIN); val w = 1248f / ids.size; ids.forEachIndexed { i, id -> add(Param(MASTER, id, 16 + i * w, 742f, w, 156f, color = Ink.ORANGE)) }
    }
    override fun back() {
        val on = s.get(MASTER, P.T_ON) > .5f; val run = s.live.playing && !stopping; val dt = ((ui.clock - last) / 1000f).coerceIn(0f, .1f); last = ui.clock; speed += ((if (run) 1f + s.get(MASTER, P.T_SPEED) * .7f else 0f) - speed) * min(1f, dt * 4); turn = (turn + speed * dt * 130) % 360; g.panel(8f, 142f, 1264f, 580f); g.box(216f, 156f, 828f, 404f, 0xFF202020.toInt(), 12f); g.frame(216f, 156f, 828f, 404f, Ink.LINE, 2f, 12f)
        for (k in 0..1) { val x = 430f + k * 400; val y = 322f; val full = if (k == 0) 128f else 104f; g.dot(x, y, 148f, 0xFF2E2E2E.toInt()); g.dot(x, y, full, 0xFF4A3528.toInt()); for (j in 0..5) g.arc(x, y, full - 8 - j * 9, turn + j * 50, 70f, 0x22FFFFFF, 1.5f); for (j in 0..2) { val a = Math.toRadians((turn + j * 120).toDouble()); g.line(x + cos(a).toFloat() * 30, y + sin(a).toFloat() * 30, x + cos(a).toFloat() * 142, y + sin(a).toFloat() * 142, 0xFFB9B9B9.toInt(), 15f) }; g.arc(x, y, 144f, 0f, 360f, 0xFFB9B9B9.toInt(), 8f); g.dot(x, y, 42f, 0xFFB9B9B9.toInt()); g.dot(x, y, 15f, Ink.WELL) }
        val tc = 0xFF6B4A36.toInt(); g.line(310f, 410f, 420f, 522f, tc, 5f); g.line(420f, 522f, 840f, 522f, tc, 5f); g.line(840f, 522f, 950f, 410f, tc, 5f); for (x in listOf(420f, 840f)) g.dot(x, 518f, 15f, 0xFF9A9A9A.toInt()); for ((i, n) in listOf("ERASE", "REC", "PLAY").withIndex()) { g.box(510f + i * 90, 494f, 72f, 44f, if (on && run) 0xFF7A4B2A.toInt() else 0xFF3C3C3C.toInt(), 5f); g.text(n, 546f + i * 90, 516f, 17f, Ink.TEXT, 0) }
        dark(216f, 574f, 828f, 136f); val f = s.live.scope; g.path.rewind(); var o = 0; for (i in 1 until 400) if (f[i - 1] <= 0 && f[i] > 0) { o = i; break }; for (i in 0 until 600 step 2) { val px = 222 + 816f * i / 598; val py = 642 - (f[(o + i).coerceAtMost(1023)] * 62).coerceIn(-62f, 62f); if (i == 0) g.path.moveTo(px, py) else g.path.lineTo(px, py) }; g.stroke(if (on) Ink.ORANGE else Ink.DIM, 2.5f); g.text("MASTER", 232f, 594f, 17f, Ink.FAINT); for (k in 0..1) { val m = ui.level(s.live.peak(MASTER, k)); g.box(1066f, 600f + k * 44, 190f, 26f, Ink.WELL); g.box(1066f, 600f + k * 44, 190 * m, 26f, if (s.live.peak(MASTER, k) > .97f) Ink.RED else Ink.GREEN); g.text("LR"[k].toString(), 1076f, 613f + k * 44, 18f, Color.WHITE) }; if (s.live.reduction > .2f) g.text("Limiter %.1f dB".format(-s.live.reduction), 1160f, 580f, 19f, Ink.YELLOW, 0)
    }
    override fun enter() { s.watchMaster = true }
    override fun leave() { s.watchMaster = false; if (stopping) stop(false) }
}
