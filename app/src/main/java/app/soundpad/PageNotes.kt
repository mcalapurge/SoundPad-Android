package app.soundpad

import android.graphics.Color
import kotlin.math.*

/** FL-style piano roll on synth tracks, step grid on drum tracks. */
class NotesPage(ui: Ui) : Page("NOTES", ui) {
    private var snap = STEP; private var erase = false; private var stamp = 0; private var suggest = false; private var lane = -1
    // view and cursor are kept here because the grid is rebuilt often
    private var cur = 0; private var pitch = 69; private var low = 57; private var view = 0; private var bars = 2; private var noteLen = STEP * 2; private var first = 0; private var page = 0
    private val SN = listOf("1/4", "1/8", "1/16", "1/32", "1/8 T", "1/16 T"); private val SV = listOf(PPQ, PPQ / 2, STEP, STEP / 2, 32, 16)
    private val clip get() = s.clip; private val len get() = clip?.len ?: (BAR * if (s.t.drum) 1 else 2)
    private val gx = 92f; private val gy = 284f; private val gb = 796f; private val lh = 108f // roll from gy to gb, lane below
    private fun pushNow(tag: String, f: (Clip) -> Unit) = s.edit(tag, true, f)

    // ---- rows: with scale lock only notes of the scale are shown, unless the clip already uses others ----
    private var rowsFor = -1; private var rows = IntArray(0)
    private fun rows(): IntArray { val fold = s.p.lock && clip?.notes?.all { Theory.inScale(it.pitch, s.p.root, s.p.sc) } != false; val k = if (fold) s.p.root * 100 + s.p.scale else 9999; if (k != rowsFor) { rowsFor = k; rows = (12..119).filter { !fold || Theory.inScale(it, s.p.root, s.p.sc) }.toIntArray() }; return rows }
    private val seen = 16; private val rh get() = (gb - gy) / seen
    private fun rowOf(p: Int): Int { val r = rows(); var i = r.binarySearch(p); if (i < 0) i = -i - 1; return i.coerceIn(0, r.size - 1) }
    private fun base() = rowOf(low).coerceIn(0, max(0, rows().size - seen))
    private fun yOf(p: Int) = gb - (rowOf(p) - base() + 1) * rh
    private val px get() = (1274 - gx) / (bars * BAR)
    private fun noteAt(t: Int, p: Int) = clip?.notes?.lastOrNull { it.pitch == p && t >= it.start && t < it.start + it.len }
    private fun follow() { val r = rowOf(pitch); val b = base(); if (r < b) low = rows()[r] else if (r >= b + seen) low = rows()[(r - seen + 1).coerceAtLeast(0)]; if (cur < view) view = cur / BAR * BAR; if (cur >= view + bars * BAR) view = (cur / BAR - bars + 1) * BAR; if (view < 0) view = 0 }
    private fun pitches(p: Int) = if (stamp == 0) listOf(p) else Theory.stackOn(p, stamp - 1, s.p.root, s.p.sc)
    private fun put(t: Int, p: Int): List<Note> { val n = pitches(p).map { Note(t, noteLen, it, s.velocity) }; pushNow("") { c -> for (x in n) { c.notes.removeAll { it.pitch == x.pitch && it.start < x.start + x.len && it.start + it.len > x.start && it.start >= x.start }; c.notes.add(x) } }; if (!s.live.playing) s.blip(n.map { it.pitch }); return n }

    // ---- suggestions ----
    private var scoreKey = ""; private var score = FloatArray(128); private var best = listOf<Int>()
    /** Notes of other tracks, or of the chords on the IDEAS page, at time [t] of this clip. */
    private fun around(t: Int): Set<Int> { val o = HashSet<Int>(); for (i in 0 until TRACKS) { if (i == s.track || s.p.tracks[i].drum) continue; val k = if (s.live.playing) s.live.slot(i) else s.slot[s.track]; val c = s.p.tracks[i].clips.getOrNull(k) ?: continue; val q = t % c.len; for (n in c.notes) if (q >= n.start && q < n.start + n.len) o.add(n.pitch) }; if (o.isEmpty() && s.p.chords.isNotEmpty()) o.addAll(Theory.chord(s.p.chords[t / BAR % s.p.chords.size], s.p.root, s.p.sc)); return o }
    private fun scores() { val c = clip; val k = "$cur ${c?.notes?.hashCode()} ${s.p.root} ${s.p.scale} ${s.track} ${s.slot[s.track]}"; if (k == scoreKey) return; scoreKey = k; val before = c?.notes?.filter { it.start < cur }?.groupBy { it.start }?.toSortedMap()?.values?.map { l -> l.maxOf { it.pitch } } ?: emptyList(); score = Theory.suggest(before, around(cur), s.p.root, s.p.sc, cur % PPQ == 0); best = score.indices.sortedByDescending { score[it] }.take(3) }
    private fun addBest() { scores(); val b = best.firstOrNull() ?: return; pitch = b; put(cur, b); cur = (cur + noteLen).let { if (it >= len) 0 else it }; follow() }

    // ---- lane under the grid: velocity or one automated parameter ----
    private fun laneIds(): List<Int> = ((clip?.lanes?.keys ?: emptySet<Int>()) + (if (s.t.drum) listOf(P.VOL, P.PAN, P.SEND_A, P.SEND_B) else listOf(P.CUT, P.RES, P.F_ENV, P.A + 2, P.A + 3, P.FM, P.HP_CUT, P.AMP_D, P.L1 + 3, P.VOL, P.PAN, P.SEND_A, P.SEND_B)) + (0 until SLOTS).filter { s.t.v[P.fx(it, 0)] > 0 }.flatMap { k -> (0..7).map { P.fx(k, 2 + it) }.filter { s.spec(s.track, it).name != "-" } }).distinct()
    private fun laneName() = if (lane < 0) "Velocity" else Params.title(s.track, lane, s.t.v)
    private fun drawLane(x0: Float, scale: Float, from: Int, span: Int, notes: List<Note>) {
        val y = gb + 6; g.box(x0, y, 1274 - x0, lh, 0xFF1D1D1D.toInt(), 0f); g.text(laneName(), 12f, y + 20, 17f, Ink.DIM, max = x0 - 14); val c = ui.color(s.track); val b = y + lh - 4; val hh = lh - 10
        if (lane < 0) for (n in notes) { if (n.start < from || n.start >= from + span) continue; val nx = x0 + (n.start - from) * scale; val v = hh * n.vel / 127; val on = n.start == cur; g.box(nx + 1, b - v, max(6f, min(STEP * scale * .5f, 14f)), v, if (on) Color.WHITE else c, 2f) }
        else { val l = clip?.lanes?.get(lane); val sp = s.spec(s.track, lane); val w = STEP * scale; for (i in from / STEP until (from + span) / STEP) { val v = l?.getOrNull(i) ?: Float.NaN; val nx = x0 + (i * STEP - from) * scale; if (v.isNaN()) g.box(nx + w / 2 - 2, b - hh * sp.norm(s.get(s.track, lane)) - 2, 4f, 4f, Ink.FAINT, 0f) else { val q = hh * sp.norm(v); g.box(nx + 1, b - q, w - 2, q, Ink.fade(Ink.RED, .35f), 0f); g.box(nx, b - q - 2, w, 4f, Ink.RED, 0f) } } }
    }
    private fun touchLane(t: Int, py: Float, notes: List<Note>) { val v = ((gb + 6 + lh - 4 - py) / (lh - 10)).coerceIn(0f, 1f); if (t !in 0 until len) return; if (lane < 0) { val n = notes.filter { abs(it.start - t) < STEP }.minByOrNull { abs(it.start - t) } ?: return; val st = n.start; s.edit("vel", false) { for (q in notes) if (q.start == st) q.vel = (v * 127).roundToInt().coerceIn(1, 127) } } else { val sp = s.spec(s.track, lane); s.edit("lane$lane") { it.lane(lane)[t / STEP] = sp.fit(sp.min + v * (sp.max - sp.min)) } } }

    /** The piano roll. */
    inner class Roll : Ctl("roll", 6f, 256f, 1268f, 656f) {
        override val grid = true; private var n: List<Note> = emptyList(); private var t0 = 0; private var p0 = 0; private var mode = 0; private var moved = false; private var sx = 0f; private var sy = 0f; private var s0 = emptyList<Note>(); private var v0 = 0; private var l0 = 0; private var tapAt = 0L; private var tapNote: Note? = null; private val fingers = HashSet<Int>(); private var held: List<Note>? = null; private var fresh = false; private var acc = 0f
        private fun tick(x: Float) = view + ((x - gx) / px).toInt(); private fun row(y: Float) = (base() + ((gb - y) / rh).toInt()).coerceIn(0, rows().size - 1)
        override fun draw(g: Gfx, ui: Ui, focus: Boolean) {
            val c = ui.color(s.track); g.box(x, y, w, h, Ink.WELL, 0f); val r = rows(); val b = base(); if (suggest) scores()
            for (i in 0 until min(seen, r.size - b)) { val p = r[b + i]; val ry = gb - (i + 1) * rh; val black = p % 12 in listOf(1, 3, 6, 8, 10); val root = p % 12 == s.p.root; g.box(gx, ry, 1274 - gx, rh - 1, if (root) 0xFF303438.toInt() else if (black) 0xFF202020.toInt() else 0xFF292929.toInt(), 0f); val down = s.live.playing && clip?.let { k -> s.live.slot(s.track) == s.slot[s.track] && k.notes.any { it.pitch == p && s.live.clipPos(s.track).toInt() in it.start until it.start + it.len } } == true
                g.box(x, ry, gx - x - 3, rh - 1, if (down) c else if (black) 0xFF333333.toInt() else 0xFFCFCFCF.toInt(), 2f); g.text(Theory.name(p), gx - 12, ry + rh / 2, 18f, if (black && !down) Ink.TEXT else Ink.DARK, 1, root); if (suggest && score[p] > .55f) { val k = best.indexOf(p); g.box(gx, ry, 1274 - gx, rh - 1, Ink.fade(Ink.GREEN, (score[p] - .5f) * .35f), 0f); if (k >= 0) { g.dot(x + 14, ry + rh / 2, 11f, Ink.GREEN); g.text("${k + 1}", x + 14, ry + rh / 2, 16f, Ink.DARK, 0, true) } } }
            var q = view / snap * snap; while (q <= view + bars * BAR) { val lx = gx + (q - view) * px; if (snap * px > 7) g.line(lx, gy, lx, gb, if (q % BAR == 0) 0xFF707070.toInt() else if (q % PPQ == 0) 0xFF454545.toInt() else 0xFF1C1C1C.toInt(), if (q % PPQ == 0) 2f else 1f); q += snap }; for (k in 0 until bars) for (j in 0..3) { val t = view + k * BAR + j * PPQ; if (j == 0 || bars <= 4) g.text(if (j == 0) "${t / BAR + 1}" else "${t / BAR + 1}.${j + 1}", gx + (t - view) * px + 6, y + 15, 17f, Ink.DIM) }
            g.c.save(); g.c.clipRect(gx, gy, 1274f, gb); val cl = clip
            for (i in 0 until TRACKS) if (i != s.track && !s.p.tracks[i].drum) s.p.tracks[i].clips[s.slot[s.track]]?.let { o -> for (k in o.notes) { val a = gx + (k.start - view) * px; if (r.binarySearch(k.pitch) >= 0) g.box(a, yOf(k.pitch) + rh * .35f, k.len * px - 1, rh * .3f, 0x38FFFFFF, 1f) } } // other tracks, faint
            if (cl != null) for (k in cl.notes) { val a = gx + (k.start - view) * px; val e = a + k.len * px; if (e < gx || a > 1274) continue; val ny = yOf(k.pitch); g.box(a + 1, ny + 1, e - a - 2, rh - 3, Ink.mix(Ink.mix(c, Ink.BG, .45f), c, k.vel / 127f), 3f); g.box(e - 6, ny + 4, 3f, rh - 9, 0x70000000, 1f); if (e - a > 52) g.text(Theory.name(k.pitch), a + 8, ny + rh / 2, 17f, Ink.DARK, -1, true) }
            val end = gx + (len - view) * px; if (end < 1274) g.box(end, gy, 1274 - end, gb - gy, 0xA0101010.toInt(), 0f)
            val on = noteAt(cur, pitch); val ca = gx + ((on?.start ?: cur) - view) * px; val col = if (focus && ui.inside) Ink.GREEN else Color.WHITE; g.box(gx + (cur - view) * px, gy, 2f, gb - gy, Ink.fade(col, .35f), 0f); g.frame(ca, yOf(pitch), (on?.len ?: snap) * px, rh - 1, col, 3f, 3f)
            if (s.live.playing && s.live.slot(s.track) == s.slot[s.track] && !s.p.songMode) { val hx = gx + (s.live.clipPos(s.track) - view) * px; g.line(hx, gy, hx, gb, Color.WHITE, 2.5f) }; g.c.restore(); drawLane(gx, px, view, bars * BAR, cl?.notes ?: emptyList()); if (focus && !ui.inside) ring(g, ui, true)
        }
        override fun down(ui: Ui, px: Float, py: Float, id: Int) {
            fingers.add(id); if (fingers.size == 2) { if (mode == 2 && fresh) { s.edit("", false) { it.notes.removeAll(n) } }; mode = 5; sx = px; sy = py; v0 = view; l0 = base(); return }; if (fingers.size > 2) return; sx = px; sy = py; moved = false; fresh = false; v0 = view; l0 = base(); n = emptyList()
            if (py > gb) { mode = 4; if (px > gx) touchLane(tick(px), py, clip?.notes ?: emptyList()); return }; if (py < gy) { mode = 6; return }; if (px < gx) { mode = 3; pitch = rows()[row(py)]; s.blip(listOf(pitch)); return }
            val t = tick(px); val p = rows()[row(py)]; if (t >= len) { mode = 6; return }; val k = noteAt(t, p); pitch = p; cur = t / snap * snap
            if (erase) { mode = 7; if (k != null) pushNow("erase") { it.notes.remove(k) }; return }
            if (k == null) { n = put(cur, p); mode = 2; fresh = true; s0 = n.map { it.copy() }; t0 = cur } else { s.mark(); cur = k.start; n = listOf(k); s0 = listOf(k.copy()); t0 = t; p0 = row(py); val e = gx + (k.start + k.len - view) * this@NotesPage.px; mode = if (e - px < 24 && k.len * this@NotesPage.px > 44) 2 else 1 }
        }
        override fun move(ui: Ui, px: Float, py: Float, id: Int) {
            if (mode == 5) { if (id == fingers.last()) { view = ((v0 - (px - sx) / this@NotesPage.px) / snap).roundToInt().times(snap).coerceIn(0, max(0, len - BAR)); low = rows()[(l0 + ((py - sy) / rh).roundToInt()).coerceIn(0, max(0, rows().size - seen))] }; return }; if (abs(px - sx) > 10 || abs(py - sy) > 10) moved = true
            when (mode) { 4 -> if (px > gx) touchLane(tick(px), py, clip?.notes ?: emptyList()); 3 -> if (moved) low = rows()[(l0 + ((py - sy) / rh).roundToInt()).coerceIn(0, max(0, rows().size - seen))]; 6 -> view = ((v0 - (px - sx) / this@NotesPage.px) / BAR).roundToInt().times(BAR).coerceIn(0, max(0, len - BAR)); 7 -> if (py in gy..gb && px > gx) noteAt(tick(px), rows()[row(py)])?.let { k -> pushNow("erase") { it.notes.remove(k) } }
                2 -> if (moved) { val l = ((tick(px) - n[0].start) / snap + 1) * snap; if (l != n[0].len && l >= snap) { n.forEach { it.len = l.coerceAtMost(len - it.start) }; noteLen = n[0].len; s.pushClip(s.track, s.slot[s.track]) } }
                1 -> if (moved) { val k = n[0]; val d = ((tick(px) - t0) / snap.toFloat()).roundToInt() * snap; val st = (s0[0].start + d).coerceIn(0, len - 1); val np = rows()[(rowOf(s0[0].pitch) + row(py.coerceIn(gy, gb - 1)) - p0).coerceIn(0, rows().size - 1)]; if (st != k.start || np != k.pitch) { if (np != k.pitch && !s.live.playing) s.blip(listOf(np)); k.start = st; k.pitch = np; cur = st; pitch = np; s.pushClip(s.track, s.slot[s.track]) } } }
        }
        override fun up(ui: Ui, px: Float, py: Float, id: Int, inside: Boolean) { fingers.remove(id); if (mode == 1 && !moved) { val k = n[0]; val now = System.currentTimeMillis(); if (tapNote === k && now - tapAt < 400) { s.edit("", false) { it.notes.remove(k) }; tapNote = null } else { tapNote = k; tapAt = now; noteLen = k.len; if (!s.live.playing) s.blip(listOf(k.pitch)) } }; if (fingers.isEmpty()) mode = 0 }
        override fun turn(ui: Ui, d: Float) { val k = noteAt(cur, pitch); acc += d * if (k != null) 2f else .35f; val q = acc.toInt(); if (q == 0) return; acc -= q; if (k != null && lane < 0) { s.edit("vel", false) { for (z in it.notes) if (z.start == k.start && (z === k || stamp > 0)) z.vel = (z.vel + q).coerceIn(1, 127) }; s.say("Velocity ${k.vel}") } else if (lane >= 0) { val sp = s.spec(s.track, lane); s.edit("lane$lane") { val l = it.lane(lane); val i = (cur / STEP).coerceIn(0, l.size - 1); l[i] = sp.fit((if (l[i].isNaN()) s.get(s.track, lane) else l[i]) + q * (sp.max - sp.min) / if (sp.whole) 1f / (sp.max - sp.min) else 60f) } } else { pitch = rows()[(rowOf(pitch) + q).coerceIn(0, rows().size - 1)]; follow() } }
        override fun act(ui: Ui, a: Act, down: Boolean, repeat: Boolean): Boolean {
            if (a == Act.OK) { if (down) { if (ui.fine) { addBest(); return true }; val k = noteAt(cur, pitch); if (k == null) { held = put(cur, pitch); fresh = true } else { s.mark(); held = listOf(k); fresh = false; if (!s.live.playing) s.blip(listOf(k.pitch)); noteLen = k.len } } else held = null; return true }; if (!down) return false
            val h = held; val dx = if (a == Act.RIGHT) 1 else if (a == Act.LEFT) -1 else 0; val dy = if (a == Act.UP) 1 else if (a == Act.DOWN) -1 else 0; val k = noteAt(cur, pitch)
            if (a == Act.ALT) { if (k != null) s.edit("", false) { it.notes.remove(k) }; return true }; if (dx == 0 && dy == 0) return false
            if (h != null) { if (fresh && dx != 0 || ui.fine && dx != 0) { for (z in h) z.len = (z.len + dx * snap).coerceIn(snap, len - z.start); noteLen = h[0].len } else { for (z in h) { z.start = (z.start + dx * snap).coerceIn(0, len - snap); z.pitch = rows()[(rowOf(z.pitch) + dy).coerceIn(0, rows().size - 1)] }; cur = h[0].start; pitch = h[0].pitch; if (dy != 0 && !s.live.playing) s.blip(h.map { it.pitch }) }; s.pushClip(s.track, s.slot[s.track]); follow(); return true }
            if (ui.fine) { if (dx != 0 && k != null) { s.edit("len", false) { k.len = (k.len + dx * snap).coerceIn(snap, len - k.start) }; noteLen = k.len } else if (dy != 0) pitch = rows()[rowOf((pitch + dy * 12).coerceIn(12, 119))] else if (dx != 0) cur = (cur + dx * BAR).coerceIn(0, len - snap); follow(); return true }
            cur = Math.floorMod(cur / snap * snap + dx * snap, len); if (dy != 0) pitch = rows()[(rowOf(pitch) + dy).coerceIn(0, rows().size - 1)]; follow(); return true
        }
        override fun hints(ui: Ui) = if (!ui.inside) "A  edit notes" else if (noteAt(cur, pitch) != null) "hold A + D-pad  move    Y + L/R  length    R-stick  velocity    X  delete" else "A  add, hold + L/R  length    Y + A  suggested note    Y + D-pad  jump"
    }

    /** The drum grid: a row per pad, a button per 16th. */
    inner class Steps : Ctl("roll", 6f, 256f, 1268f, 656f) {
        override val grid = true; private val lx = 196f; private val cw = (1274 - lx) / 16; private val ch = (gb - 262) / 8; private var mode = 0; private var add = false; private var sy = 0f; private var f0 = 0; private var moved = false; private var acc = 0f; private var held = false
        private fun at(st: Int, pad: Int) = clip?.notes?.firstOrNull { it.pitch == pad && it.start / STEP == st }
        private fun set(st: Int, pad: Int, on: Boolean) { if (st * STEP >= len) return; val k = at(st, pad); if (on && k == null) { pushNow("step") { it.notes.add(Note(st * STEP, STEP / 2, pad, s.velocity)) }; if (!s.live.playing) s.blip(listOf(pad)) } else if (!on && k != null) pushNow("step") { c -> c.notes.removeAll { it.pitch == pad && it.start / STEP == st } } }
        override fun draw(g: Gfx, ui: Ui, focus: Boolean) {
            val c = ui.color(s.track); g.box(x, y, w, h, Ink.WELL, 0f); val head = if (s.live.playing && s.live.slot(s.track) == s.slot[s.track] && !s.p.songMode) (s.live.clipPos(s.track) / STEP).toInt() else -1; val cs = cur / STEP
            for (r in 0 until 8) { val p = first + r; val ry = 262 + r * ch; val sel = s.pad == p; val m = s.t.v[P.drum(p, 0)].roundToInt(); g.box(x + 2, ry + 2, lx - x - 8, ch - 4, if (sel) c else Ink.PANEL); g.box(x + 2, ry + 2, lx - x - 8, ch - 4, Ink.fade(Color.WHITE, s.live.flash(p) * .6f)); g.text("${p + 1}", x + 12, ry + ch / 2, 18f, if (sel) Ink.DARK else Ink.DIM); g.text(s.t.samples[p]?.takeIf { m == Params.SAMPLE }?.removeSuffix(".wav") ?: Params.MODELS[m], x + 42, ry + ch / 2, 21f, if (sel) Ink.DARK else Ink.TEXT, -1, true, lx - x - 56)
                for (i in 0 until 16) { val st = page * 16 + i; val sx = lx + i * cw; val k = at(st, p); val dim = st * STEP >= len; g.box(sx + 3, ry + 3, cw - 6, ch - 6, if (dim) 0xFF191919.toInt() else if (i / 4 % 2 == 0) 0xFF3B3B3B.toInt() else 0xFF2C2C2C.toInt(), 5f); if (k != null) g.box(sx + 3, ry + 3, cw - 6, ch - 6, Ink.mix(Ink.mix(c, Ink.BG, .55f), c, k.vel / 127f), 5f); if (st == head) g.box(sx + 3, ry + 3, cw - 6, ch - 6, if (k != null) 0xB0FFFFFF.toInt() else 0x30FFFFFF, 5f); if (sel && st == cs) g.frame(sx + 1, ry + 1, cw - 2, ch - 2, if (focus && ui.inside) Ink.GREEN else Color.WHITE, 3f, 6f) } }
            drawLane(lx, cw / STEP, page * BAR, BAR, clip?.notes?.filter { it.pitch == s.pad } ?: emptyList()); if (focus && !ui.inside) ring(g, ui, true)
        }
        private fun lane(px: Float, py: Float) { if (px > lx) { val i = page * 16 + ((px - lx) / cw).toInt().coerceIn(0, 15); cur = i * STEP; touchLane(i * STEP, py, clip?.notes?.filter { it.pitch == s.pad } ?: emptyList()) } }
        override fun down(ui: Ui, px: Float, py: Float, id: Int) { sy = py; f0 = first; moved = false; if (py > gb) { mode = 3; lane(px, py); return }; val r = ((py - 262) / ch).toInt().coerceIn(0, 7); if (px < lx) { mode = 2; s.pad = first + r; s.padDown(id, s.pad); return }; mode = 1; val st = page * 16 + ((px - lx) / cw).toInt().coerceIn(0, 15); s.pad = first + r; cur = min(st * STEP, len - STEP); add = at(st, s.pad) == null; set(st, s.pad, add) }
        override fun move(ui: Ui, px: Float, py: Float, id: Int) { when (mode) { 3 -> lane(px, py); 2 -> { val n = (f0 + ((sy - py) / ch).roundToInt()).coerceIn(0, 8); if (n != first) { first = n; s.padUp(id) } } 1 -> if (px > lx && py < gb) { val st = page * 16 + ((px - lx) / cw).toInt().coerceIn(0, 15); if (st * STEP < len) { cur = st * STEP; set(st, s.pad, add) } } } }
        override fun up(ui: Ui, px: Float, py: Float, id: Int, inside: Boolean) { s.padUp(id); mode = 0 }
        override fun turn(ui: Ui, d: Float) { acc += d * 2; val q = acc.toInt(); if (q == 0) return; acc -= q; val k = at(cur / STEP, s.pad); if (lane >= 0) { val sp = s.spec(s.track, lane); s.edit("lane$lane") { val l = it.lane(lane); val i = (cur / STEP).coerceIn(0, l.size - 1); l[i] = sp.fit((if (l[i].isNaN()) s.get(s.track, lane) else l[i]) + q * (sp.max - sp.min) / 60f) } } else if (k != null) { s.edit("vel", false) { k.vel = (k.vel + q).coerceIn(1, 127) }; s.say("Velocity ${k.vel}") } }
        override fun act(ui: Ui, a: Act, down: Boolean, repeat: Boolean): Boolean {
            if (a == Act.OK) { held = down; if (down) { add = at(cur / STEP, s.pad) == null; set(cur / STEP, s.pad, add) }; return true }; if (!down) return false; val dx = if (a == Act.RIGHT) 1 else if (a == Act.LEFT) -1 else 0
            if (dx != 0) { cur = Math.floorMod(cur / STEP + dx * if (ui.fine) 4 else 1, len / STEP) * STEP; page = cur / BAR; if (held) set(cur / STEP, s.pad, add) } else if (a == Act.UP || a == Act.DOWN) { s.pad = Math.floorMod(s.pad + if (a == Act.DOWN) 1 else -1, PADS); first = first.coerceIn(max(0, s.pad - 7), min(8, s.pad)) } else if (a == Act.ALT) set(cur / STEP, s.pad, false) else return false; return true
        }
        override fun hints(ui: Ui) = if (!ui.inside) "A  edit steps" else "A  step on / off, hold + L/R  paint    Y + L/R  jump a beat    R-stick  velocity    X  clear"
    }

    // kept, not rebuilt: they remember held buttons and fingers
    private val roll = Roll(); private val steps = Steps()
    override fun build() {
        cur = cur.coerceIn(0, len - 1); page = page.coerceIn(0, len / BAR - 1).coerceAtLeast(0); if (view >= len) view = 0; if (s.t.drum) cur = cur / STEP * STEP; val drum = s.t.drum; if (lane >= 0 && s.spec(s.track, lane).name == "-") lane = -1
        val n = 8; val w = 1268f / n; var i = 0; fun slot(k: Int = 1): Pair<Float, Float> { val x = 6 + i * w; i += k; return x to w * k - 6 }
        val y = 198f; val h = 52f
        slot().let { (x, q) -> add(Field("clip", x, y, q, h, "Clip", { "${s.slot[s.track] + 1}" }, open = { ui.menu("Which clip?", List(SCENES) { k -> "Scene ${k + 1}" + if (s.t.clips[k] == null) "  (empty)" else "" }, s.slot[s.track]) { s.slot[s.track] = it; if (s.live.playing && !s.p.songMode && s.clip != null) s.launch(s.track, it) } }) { d -> s.slot[s.track] = (s.slot[s.track] + d.roundToInt()).coerceIn(0, SCENES - 1); ui.relayout() }) }
        slot().let { (x, q) -> add(Field("len", x, y, q, h, "Bars", { "${len / BAR}" }) { d -> s.edit("len") { it.resize((it.len / BAR + d.roundToInt()).coerceIn(1, 16) * BAR) }; ui.relayout() }) }
        if (drum) { slot().let { (x, q) -> add(Field("page", x, y, q, h, "Bar", { "${page + 1} / ${len / BAR}" }) { d -> page = (page + d.roundToInt()).coerceIn(0, len / BAR - 1); cur = page * BAR }) }
            slot().let { (x, q) -> add(Button("fill", x, y, q, h, { "Fill row" }) { ui.menu("${s.pad + 1}: fill the row", listOf("Every beat", "Every 1/8", "Every 1/16", "Off-beats", "Beats 2 and 4", "Clear row")) { k -> pushNow("") { c -> c.notes.removeAll { it.pitch == s.pad }; val (every, off) = listOf(4 to 0, 2 to 0, 1 to 0, 4 to 2, 8 to 4, 0 to 0)[k]; if (every > 0) for (st in off until c.steps step every) c.notes.add(Note(st * STEP, STEP / 2, s.pad, s.velocity)) } } }) }
            slot().let { (x, q) -> add(Field("vel", x, y, q, h, "Vel", { "${s.velocity}" }) { s.velocity = s.velocity + it.roundToInt() * 5 }) } }
        else { slot().let { (x, q) -> add(Field("snap", x, y, q, h, "Snap", { SN[SV.indexOf(snap)] }, open = { ui.menu("Snap to", SN, SV.indexOf(snap)) { snap = SV[it] } }) { d -> snap = SV[(SV.indexOf(snap) + d.roundToInt()).coerceIn(0, SV.size - 1)] }) }
            slot().let { (x, q) -> add(Field("zoom", x, y, q, h, "Show", { "$bars" }) { d -> val z = listOf(1, 2, 4, 8); bars = z[(z.indexOf(bars) + d.roundToInt().coerceIn(-1, 1)).coerceIn(0, 3)]; follow() }) }
            slot().let { (x, q) -> val l = listOf("Note") + Theory.CHORDS; add(Field("stamp", x, y, q, h, "", { if (stamp == 0) "Single notes" else "+ ${l[stamp]}" }, open = { ui.menu("Each note adds a", l, stamp) { stamp = it } }) { d -> stamp = Math.floorMod(stamp + d.roundToInt(), l.size) }) } }
        slot().let { (x, q) -> if (drum) add(Button("erase", x, y, q, h, { "Groove..." }) { ui.goto("IDEAS") }) else add(object : Button("suggest", x, y, q, h, { "Suggest" }, { suggest }, Ink.GREEN, go = { suggest = !suggest; if (suggest) s.say("Green rows fit best. Y + A adds the best one, or use Tools") }) { override fun hints(ui: Ui) = "A  show which notes fit at the cursor" }) }
        slot().let { (x, q) -> add(Field("lane", x, y, q, h, "", { laneName() }, open = { val l = laneIds(); ui.menu("Show below the notes", listOf("Velocity") + l.map { (if (clip?.lanes?.containsKey(it) == true) "* " else "") + Params.title(s.track, it, s.t.v) }, if (lane < 0) 0 else l.indexOf(lane) + 1) { k -> lane = if (k == 0) -1 else l[k - 1] } }) { d -> val l = listOf(-1) + laneIds(); lane = l[Math.floorMod(l.indexOf(lane) + d.roundToInt(), l.size)] }) }
        slot().let { (x, q) -> add(Button("tools", x, y, q, h, { if (erase) "ERASING" else "Tools..." }, { erase }, Ink.RED) { tools() }) }
        add(if (drum) steps else roll)
    }
    private fun tools() {
        val names = listOf("Add suggested note", if (erase) "Draw with touch" else "Erase with touch", "Quantise", "Humanise", "Octave up", "Octave down", "Scale step up", "Scale step down", "Legato", "Reverse", "Double length", "Half speed", "Double speed", "Clear automation", "Clear notes")
        ui.menu("Tools", names) { k -> val c = clip; if (k == 0) { if (!s.t.drum) { suggest = true; addBest() }; return@menu }; if (k == 1) { erase = !erase; return@menu }; if (c == null) return@menu; val r = kotlin.random.Random(System.nanoTime()); val drum = s.t.drum
            s.edit("", false) { when (k) { 2 -> c.notes.forEach { it.start = (it.start + snap / 2) / snap * snap % c.len }; 3 -> c.notes.forEach { it.vel = (it.vel + r.nextInt(-14, 15)).coerceIn(1, 127); it.start = (it.start + r.nextInt(-2, 4)).coerceIn(0, c.len - 1) }; 4, 5 -> if (!drum) c.notes.forEach { it.pitch = (it.pitch + if (k == 4) 12 else -12).coerceIn(0, 127) }; 6, 7 -> if (!drum) c.notes.forEach { it.pitch = Theory.step(it.pitch, if (k == 6) 1 else -1, s.p.root, s.p.sc) }
                8 -> { val st = c.notes.map { it.start }.distinct().sorted(); c.notes.forEach { n -> n.len = ((st.firstOrNull { it > n.start } ?: c.len) - n.start).coerceAtLeast(1) } } 9 -> c.notes.forEach { it.start = (c.len - it.start - if (drum) STEP else it.len).coerceIn(0, c.len - 1) }; 10 -> if (c.len <= BAR * 8) c.double(); 11 -> if (c.len <= BAR * 8) { c.resize(c.len * 2); c.notes.forEach { it.start *= 2; it.len *= 2 } }; 12 -> { c.notes.forEach { it.start /= 2; it.len = max(1, it.len / 2) }; if (c.len > BAR) c.resize(c.len / 2) else c.notes.addAll(c.notes.map { it.copy(start = it.start + c.len / 2) }) } 13 -> c.lanes.clear(); 14 -> c.notes.clear() } }
            if (k == 4 || k == 5) { pitch = (pitch + if (k == 4) 12 else -12).coerceIn(12, 119); follow() }; if (k >= 13) s.say("Cleared (Undo brings it back)") }
    }
    private var seenTrack = -1; private var seenSlot = -1
    override fun back() { if (seenTrack != s.track || seenSlot != s.slot[s.track]) { seenTrack = s.track; seenSlot = s.slot[s.track]; view = 0; cur = 0; val c = clip; if (c != null && c.notes.isNotEmpty() && !s.t.drum) { val lo = c.notes.minOf { it.pitch }; val hi = c.notes.maxOf { it.pitch }; low = rows()[(rowOf((lo + hi) / 2) - seen / 2).coerceIn(0, max(0, rows().size - seen))]; pitch = rows()[rowOf(c.notes.minBy { it.start }.pitch)] } else if (!s.t.drum) { pitch = (s.t.octave + 1) * 12 + s.p.root; low = pitch } } }
    override fun enter() { focus = "roll" }
}
