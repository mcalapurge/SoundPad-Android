package app.soundpad

import android.graphics.Color
import kotlin.math.*

/** Ableton-style clip launcher: a column per track, a row per scene. */
class ClipsPage(ui: Ui) : Page("CLIPS", ui) {
    override val tracks = 0; init { focus = "c0.0" }
    private var off = 0; private var board: Clip? = null
    private val cw = 141f; private val rh = 62f; private val y0 = 188f

    inner class Cell(val t: Int, val sc: Int) : Ctl("c$t.$sc", 6 + t * cw, y0 + (sc - off) * rh, cw - 5, rh - 5) {
        private val clip get() = s.p.tracks[t].clips[sc]
        override fun draw(g: Gfx, ui: Ui, focus: Boolean) {
            val c = clip; val col = ui.color(t); val sel = s.track == t && s.slot[t] == sc; val on = s.live.slot(t) == sc && !s.p.songMode; val q = s.live.queued(t) == sc
            if (c == null) { g.box(x, y, w, h, 0xFF222222.toInt()); if (sel) g.text("+ new", cx, cy, 20f, Ink.DIM, 0) else g.box(x + 12, cy - 4, 8f, 8f, Ink.LINE, 0f) }
            else {
                g.box(x, y, w, h, if (on) col else Ink.mix(col, Ink.BG, .38f)); if (q && ui.clock / 200 % 2 == 0L) g.frame(x, y, w, h, Ink.TEXT, 3f)
                val a = x + 30; val b = w - 36; if (c.notes.isNotEmpty()) { val lo = c.notes.minOf { it.pitch }; val hi = max(lo + 6, c.notes.maxOf { it.pitch }); for (n in c.notes) if (n.start < c.len) g.box(a + b * n.start / c.len, y + 8 + (h - 24) * (hi - n.pitch) / (hi - lo), max(2.5f, b * min(n.len, c.len - n.start) / c.len - 1), 4f, 0xB0101010.toInt(), 0f) }
                g.tri(x + 15, cy, 9f, 0, if (on && s.live.playing) 0xFF0C5A12.toInt() else Ink.DARK); if (on && s.live.playing) g.box(x + 3, y + h - 7, (w - 6) * (s.live.clipPos(t) / c.len).coerceIn(0f, 1f), 4f, Color.WHITE, 1f)
            }
            if (sel) g.frame(x, y, w, h, Color.WHITE, 2f); ring(g, ui, focus)
        }
        override fun press(ui: Ui) { val was = s.track == t && s.slot[t] == sc; s.slot[t] = sc; s.bus = t; if (clip != null) { if (s.p.songMode) s.setSong(false); s.launch(t, sc); if (!s.live.playing) s.play() } else if (was) { s.edit { }; ui.goto("NOTES") }; ui.relayout() }
        override fun alt(ui: Ui) { if (clip != null) { s.slot[t] = sc; s.bus = t; s.putClip(t, sc, null); s.say("Clip deleted (Undo brings it back)") } }
        override fun hints(ui: Ui) = if (clip == null) "A  select, again for a new clip    Y  menu" else "A  launch    Y  menu    X  delete"
        fun options() { s.slot[t] = sc; s.bus = t; if (clip == null) ui.menu("Empty clip", listOf("New clip", "Paste")) { if (it == 0) { s.edit { }; ui.goto("NOTES") } else paste() } else ui.menu("${s.t.name}, scene ${sc + 1}", listOf("Edit notes", "Copy", "Paste over", "Duplicate below", "Double length", "Delete")) { when (it) { 0 -> ui.goto("NOTES"); 1 -> copy(); 2 -> paste(); 3 -> dup(); 4 -> s.edit { c -> if (c.len <= BAR * 8) c.double() }; else -> alt(ui) } } }
    }
    private fun copy() { board = s.clip?.copy(); s.say(if (board == null) "This place is empty" else "Clip copied") }
    private fun paste() { val b = board; if (b == null) s.say("Copy a clip first") else s.putClip(s.track, s.slot[s.track], b.copy()) }
    private fun dup() { val c = s.clip ?: return; val k = (s.slot[s.track] + 1 until SCENES).firstOrNull { s.t.clips[it] == null }; if (k == null) { s.say("No empty place below"); return }; s.putClip(s.track, k, c.copy()); s.slot[s.track] = k; s.say("Copied to scene ${k + 1}"); if (k > off + 7) off = k - 7; focus = "c${s.track}.$k" }

    override fun build() {
        for (t in 0 until TRACKS) add(object : Button("t$t", 6 + t * cw, 138f, cw - 5, 46f, { s.p.tracks[t].name }, { s.track == t }, ui.color(t), 20f, go = { if (s.track == t) ui.type("Track name", s.p.tracks[t].name) { n -> s.mark(); s.p.tracks[t].name = n } else s.bus = t }) { override fun hints(ui: Ui) = "A  select, again to rename" })
        add(Button("stopall", 6 + 8 * cw, 138f, 138f, 46f, { "Stop all" }, size = 20f) { s.stopAll() })
        for (r in 0 until 8) { val sc = r + off; for (t in 0 until TRACKS) add(Cell(t, sc)); add(object : Button("s$sc", 6 + 8 * cw, y0 + r * rh, 138f, rh - 5, { "   Scene ${sc + 1}" }, size = 20f, go = { s.scene(sc) }) { override fun draw(g: Gfx, ui: Ui, focus: Boolean) { super.draw(g, ui, focus); g.tri(x + 16, cy, 8f, 0, Ink.GREEN) }; override fun hints(ui: Ui) = "A  launch the whole row" }) }
        val y = y0 + 8 * rh; for (t in 0 until TRACKS) add(object : Button("x$t", 6 + t * cw, y, cw - 5, 44f, { "" }, go = { s.launch(t, -1) }) { override fun draw(g: Gfx, ui: Ui, focus: Boolean) { super.draw(g, ui, focus); g.box(cx - 8, cy - 8, 16f, 16f, if (s.live.slot(t) >= 0) Ink.TEXT else Ink.FAINT, 1f) }; override fun hints(ui: Ui) = "A  stop this track" })
        add(Button("more", 6 + 8 * cw, y, 138f, 44f, { if (off == 0) "Scenes 9-16" else "Scenes 1-8" }, size = 20f) { off = if (off == 0) 8 else 0; ui.relayout() })
        val b = 748f; val n = 7; val bw = 1268f / n; var i = 0; fun bt(k: String, l: String, f: () -> Unit) { add(Button(k, 6 + i++ * bw, b + 92, bw - 6, 60f, { l }, go = f)) }
        bt("edit", "Edit notes") { if (s.clip == null) s.edit { }; ui.goto("NOTES") }; bt("copy", "Copy") { copy() }; bt("paste", "Paste") { paste() }; bt("dup", "Duplicate") { dup() }; bt("dbl", "Double") { s.edit(make = false) { if (it.len <= BAR * 8) it.double() } }; bt("del", "Delete") { if (s.clip != null) s.putClip(s.track, s.slot[s.track], null) }; bt("song", "Scene to song") { toSong() }
        add(Field("len", 560f, b + 26, 230f, 54f, "Length", { s.clip?.let { "${it.len / BAR} bar${if (it.len > BAR) "s" else ""}" } ?: "-" }) { d -> s.edit("len", false) { it.resize((it.len / BAR + d.roundToInt()).coerceIn(1, 16) * BAR) } })
        add(Field("quant", 800f, b + 26, 250f, 54f, "Launch", { QN[QV.indexOf(s.p.quant).coerceAtLeast(0)] }, open = { ui.menu("Clips start at the next", QN, QV.indexOf(s.p.quant)) { s.setQuant(QV[it]) } }) { d -> s.setQuant(QV[(QV.indexOf(s.p.quant) + d.roundToInt()).coerceIn(0, QV.size - 1)]) })
        add(Button("col", 1060f, b + 26, 214f, 54f, { "Track colour" }, { true }, ui.color(s.track)) { s.mark(); s.t.color = (s.t.color + 1) % 16; ui.relayout() })
    }
    private val QN = listOf("Now", "Beat", "1 bar", "2 bars", "4 bars"); private val QV = listOf(0, PPQ, BAR, BAR * 2, BAR * 4)
    private fun toSong() { val sc = s.slot[s.track]; if (s.p.tracks.all { it.clips[sc] == null }) { s.say("Scene ${sc + 1} is empty"); return }; val at = s.p.songBars; val n = max(4, s.p.tracks.maxOf { (it.clips[sc]?.len ?: 0) / BAR }); s.editSong { for (t in s.p.tracks) if (t.clips[sc] != null) t.blocks.add(Block(at, n, sc)) }; s.say("Scene ${sc + 1} added to the song at bar ${at + 1}") }
    override fun back() { g.panel(6f, 744f, 1268f, 168f); val c = s.clip; g.dot(30f, 776f, 8f, ui.color(s.track)); g.text("${s.t.name}   scene ${s.slot[s.track] + 1}", 48f, 776f, 26f, bold = true, max = 480f); g.text(if (c == null) "Empty" else "${c.notes.size} notes" + if (c.lanes.isNotEmpty()) ", ${c.lanes.size} automation" else "", 48f, 810f, 21f, Ink.DIM) }
    override fun act(a: Act, down: Boolean): Boolean {
        val c = ui.focused as? Cell ?: return false; if (!down) return false
        if (a == Act.FINE) { c.options(); return true }
        if (a == Act.DOWN && c.sc == off + 7 && off < 8) { off++; focus = "c${c.t}.${c.sc + 1}"; ui.relayout(); return true }; if (a == Act.UP && c.sc == off && off > 0) { off--; focus = "c${c.t}.${c.sc - 1}"; ui.relayout(); return true }; return false
    }
}

/** The timeline: clips placed as blocks, one row per track. */
class SongPage(ui: Ui) : Page("SONG", ui) {
    override val tracks = 0; private var bars = 32; private var view = 0; private var cur = 0; private var lastLen = 4
    private val gx = 130f; private val gy = 244f; private val rh = 82f; private val bw get() = (1274 - gx) / bars
    private fun at(t: Int, bar: Int) = s.p.tracks[t].blocks.firstOrNull { bar >= it.bar && bar < it.bar + it.bars }
    private fun free(t: Int, b: Block?, bar: Int, n: Int) = bar >= 0 && n >= 1 && s.p.tracks[t].blocks.none { it !== b && it.bar < bar + n && it.bar + it.bars > bar }
    private fun clips(t: Int) = (0 until SCENES).filter { s.p.tracks[t].clips[it] != null }
    private fun move(t: Int, b: Block, d: Int) { if (d != 0 && free(t, b, b.bar + d, b.bars)) s.editSong("mv$t") { b.bar += d } }
    private fun size(t: Int, b: Block, n: Int) { if (n != b.bars && n in 1..256 && free(t, b, b.bar, n)) { s.editSong("sz$t") { b.bars = n }; lastLen = n } }
    private fun choose(t: Int, bar: Int) { val l = clips(t); if (l.isEmpty()) { s.say("Make a clip on this track first"); return }; val b = at(t, bar); ui.menu("${s.p.tracks[t].name}: which clip?", l.map { "Scene ${it + 1}  (${s.p.tracks[t].clips[it]!!.len / BAR} bars)" }, l.indexOf(b?.clip ?: s.slot[t])) { k -> if (b != null) s.editSong { b.clip = l[k] } else place(t, bar, l[k]) } }
    private fun place(t: Int, bar: Int, clip: Int) { var n = lastLen; while (n > 1 && !free(t, null, bar, n)) n--; if (free(t, null, bar, n)) { s.editSong { s.p.tracks[t].blocks.add(Block(bar, n, clip)) }; s.slot[t] = clip } }
    private fun tap(t: Int, bar: Int) { val l = clips(t); if (l.size == 1 && at(t, bar) == null) place(t, bar, l[0]) else choose(t, bar) }

    inner class Line : Ctl("line", 6f, 200f, 1268f, 44 + rh * 8 + 4) {
        override val grid = true; private var b: Block? = null; private var t = 0; private var from = 0; private var b0 = 0; private var n0 = 0; private var edge = false; private var moved = false; private var held = false; private var used = false; private var ruler = false; private var v0 = 0; private var x0 = 0f
        private fun bar(px: Float) = view + floor((px - gx) / bw).toInt()
        override fun draw(g: Gfx, ui: Ui, focus: Boolean) {
            g.box(x, y, w, h, Ink.WELL); val end = s.p.songBars
            for (i in 0..bars) { val q = view + i; val px = gx + i * bw; val big = q % 4 == 0; if (big || bars <= 32) g.line(px, if (big) y + 20 else gy, px, y + h, if (big) 0xFF3A3A3A.toInt() else 0xFF232323.toInt(), if (big) 2f else 1f); if (i < bars && q % (if (bars > 32) 8 else 4) == 0) g.text("${q + 1}", px + 6, y + 21, 19f, Ink.DIM) }
            if (s.p.loop) { val a = (gx + (s.p.loopA - view) * bw).coerceIn(gx, 1274f); val e = (gx + (s.p.loopB - view) * bw).coerceIn(gx, 1274f); g.box(a, y + 34, e - a, 8f, Ink.YELLOW, 2f) }
            for (t in 0 until TRACKS) { val ty = gy + t * rh; val c = ui.color(t); g.box(x, ty + 2, gx - x - 4, rh - 4, if (s.track == t) c else Ink.PANEL); g.text(s.p.tracks[t].name, x + 10, ty + rh / 2, 20f, if (s.track == t) Ink.DARK else Ink.TEXT, -1, true, gx - 24); g.line(gx, ty + rh, 1274f, ty + rh, 0xFF262626.toInt(), 1f)
                for (b in s.p.tracks[t].blocks) { val a = gx + (b.bar - view) * bw; val e = a + b.bars * bw; if (e < gx || a > 1274) continue; val l = max(a, gx); val r = min(e, 1274f); g.box(l + 1, ty + 4, r - l - 2, rh - 8, Ink.mix(c, Ink.BG, .2f)); g.box(l + 1, ty + 4, r - l - 2, 24f, c); g.text("${b.clip + 1}", l + 9, ty + 17, 19f, Ink.DARK, -1, true, max(1f, r - l - 10))
                    val cl = s.p.tracks[t].clips[b.clip] ?: continue; if (cl.notes.isEmpty()) continue; val lo = cl.notes.minOf { it.pitch }; val hi = max(lo + 8, cl.notes.maxOf { it.pitch }); val px = bw / BAR; var z = 0; while (z < b.bars * BAR) { val zx = a + z * px; if (zx < 1274 && zx + cl.len * px > gx) for (n in cl.notes) { val nx = zx + n.start * px; if (nx >= l && nx < r - 2 && n.start + z < b.bars * BAR) g.box(nx, ty + 32 + (rh - 46) * (hi - n.pitch) / (hi - lo), max(1.5f, min(n.len * px - .5f, r - nx - 2)), 3.5f, 0xC0101010.toInt(), 0f) }; z += cl.len } } }
            if (end in view..view + bars) g.line(gx + (end - view) * bw, gy, gx + (end - view) * bw, y + h, Ink.RED, 2f); val st = gx + (s.songStart - view) * bw; if (st in gx - 1..1274f) g.tri(st, y + 26, 9f, 1, Ink.GREEN)
            if (s.live.playing && s.p.songMode) { val px = gx + (s.live.pos / BAR - view) * bw; if (px in gx..1274f) g.line(px, y + 20, px, y + h, Color.WHITE, 2.5f) }
            val k = at(s.track, cur); val a = gx + ((k?.bar ?: cur) - view) * bw; val cw = (k?.bars ?: 1) * bw; g.frame(max(a, gx), gy + s.track * rh + 2, min(cw, 1274 - max(a, gx)), rh - 4, if (ui.inside && focus) Ink.GREEN else Color.WHITE, 3f); if (focus && !ui.inside) ring(g, ui, true)
        }
        override fun down(ui: Ui, px: Float, py: Float, id: Int) { moved = false; x0 = px; ruler = py < gy || px < gx; v0 = view; b = null; if (py >= gy) { t = ((py - gy) / rh).toInt().coerceIn(0, 7); s.bus = t }; if (ruler) return; from = bar(px); cur = from.coerceAtLeast(0); b = at(t, from); b?.let { b0 = it.bar; n0 = it.bars; val e = gx + (it.bar + it.bars - view) * bw; edge = e - px < 34 && it.bars * bw > 60 } }
        override fun move(ui: Ui, px: Float, py: Float, id: Int) { if (abs(px - x0) > 14) moved = true; if (!moved) return; val k = b; if (ruler || k == null) { view = (v0 - ((px - x0) / bw).roundToInt()).coerceIn(0, 512); return }; val d = bar(px) - from; if (edge) size(t, k, n0 + d) else { move(t, k, b0 + d - k.bar); cur = k.bar } }
        override fun up(ui: Ui, px: Float, py: Float, id: Int, inside: Boolean) { if (moved || !inside) return; if (py < gy) { s.seek(max(0, bar(px))); cur = s.songStart } else if (px >= gx) tap(t, cur) }
        private fun follow() { if (cur < view) view = cur / 4 * 4; if (cur >= view + bars) view = (cur - bars) / 4 * 4 + 4 }
        override fun turn(ui: Ui, d: Float) { acc += d * .5f; val n = acc.toInt(); if (n != 0) { acc -= n; cur = max(0, cur + n); follow() } }; private var acc = 0f
        override fun act(ui: Ui, a: Act, down: Boolean, repeat: Boolean): Boolean {
            val k = at(s.track, cur); if (a == Act.OK) { if (down) { held = true; used = false } else if (held) { held = false; if (!used) tap(s.track, cur) }; return true }; if (!down) return false
            val d = if (a == Act.RIGHT) 1 else -1
            when (a) { Act.LEFT, Act.RIGHT -> { if (held && k != null) { used = true; val o = k.bar; move(s.track, k, d); cur += k.bar - o } else if (ui.fine && k != null) size(s.track, k, k.bars + d) else cur = max(0, if (k != null) (if (d > 0) k.bar + k.bars else k.bar - 1) else cur + d); follow() } Act.UP, Act.DOWN -> { val n = s.track + if (a == Act.DOWN) 1 else -1; if (n < 0) return false.also { ui.focus(ctls.first { it.key == "loop" }) }; s.bus = min(7, n) } Act.ALT -> if (k != null) s.editSong { s.p.tracks[s.track].blocks.remove(k) } else -> return false }; return true
        }
        override fun hints(ui: Ui) = if (!ui.inside) "A  edit the timeline" else if (at(s.track, cur) != null) "A  change clip    hold A + L/R  move    Y + L/R  length    X  delete" else "A  place a clip    R-stick  scroll"
    }
    private val line = Line() // kept, not rebuilt: it remembers held buttons and fingers
    override fun build() {
        var x = 6f; fun next(w: Float): Float { val q = x; x += w + 6; return q }
        add(Button("loop", next(110f), 138f, 110f, 54f, { "Loop" }, { s.p.loop }, Ink.YELLOW) { s.editSong { s.p.loop = !s.p.loop } })
        add(Field("la", next(150f), 138f, 150f, 54f, "From", { "${s.p.loopA + 1}" }) { d -> s.editSong("loop") { s.p.loopA = (s.p.loopA + d.roundToInt()).coerceIn(0, 511); if (s.p.loopB <= s.p.loopA) s.p.loopB = s.p.loopA + 1 } })
        add(Field("lb", next(150f), 138f, 150f, 54f, "To", { "${s.p.loopB}" }) { d -> s.editSong("loop") { s.p.loopB = (s.p.loopB + d.roundToInt()).coerceIn(s.p.loopA + 1, 512) } })
        add(Field("zoom", next(200f), 138f, 200f, 54f, "Show", { "$bars bars" }) { d -> val z = listOf(16, 32, 64, 128); bars = z[(z.indexOf(bars) + d.roundToInt().coerceIn(-1, 1)).coerceIn(0, 3)] })
        add(Button("here", next(180f), 138f, 180f, 54f, { "Start here" }) { s.seek(cur) })
        add(Button("scene", next(200f), 138f, 200f, 54f, { "Add scene..." }) { val l = (0 until SCENES).filter { k -> s.p.tracks.any { it.clips[k] != null } }; ui.menu("Add which scene at the end?", l.map { k -> "Scene ${k + 1}  (${s.p.tracks.count { it.clips[k] != null }} clips)" }) { i -> val k = l[i]; val a = s.p.songBars; s.editSong { for (t in s.p.tracks) if (t.clips[k] != null) t.blocks.add(Block(a, max(4, lastLen), k)) } } })
        add(Button("clear", next(218f), 138f, 236f, 54f, { "Clear song" }) { ui.ask("Remove every block from the timeline?", "Clear") { s.editSong { for (t in s.p.tracks) t.blocks.clear() } } })
        add(line)
    }
    override fun enter() { if (!s.p.songMode) s.say("Turn CLIPS to SONG at the top to hear the timeline") }
}
