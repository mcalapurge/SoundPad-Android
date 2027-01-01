package app.soundpad

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.Context
import android.graphics.*
import android.text.InputFilter
import android.view.*
import android.widget.EditText
import kotlin.math.*

object Ink {
    const val BG = 0xFF1B1B1B.toInt(); const val PANEL = 0xFF2A2A2A.toInt(); const val RAISED = 0xFF3A3A3A.toInt(); const val WELL = 0xFF151515.toInt(); const val LINE = 0xFF444444.toInt(); const val TEXT = 0xFFDADADA.toInt(); const val DIM = 0xFF969696.toInt(); const val FAINT = 0xFF5C5C5C.toInt(); const val DARK = 0xFF161616.toInt()
    const val ORANGE = 0xFFFFAD56.toInt(); const val BLUE = 0xFF4FC3E0.toInt(); const val GREEN = 0xFF8BD17C.toInt(); const val RED = 0xFFF2605A.toInt(); const val YELLOW = 0xFFF0D458.toInt()
    val TRACK = intArrayOf(0xFFFF9A5C.toInt(), 0xFFE8C547.toInt(), 0xFFA5D65A.toInt(), 0xFF4FC3E0.toInt(), 0xFF7D9CF5.toInt(), 0xFFC78BEA.toInt(), 0xFFF283B0.toInt(), 0xFF5FD3A8.toInt(), 0xFFD9735B.toInt(), 0xFFC4AE6A.toInt(), 0xFF7FB069.toInt(), 0xFF5B9BB0.toInt(), 0xFF8888C8.toInt(), 0xFFA878A8.toInt(), 0xFFB8B8B8.toInt(), 0xFF808080.toInt())
    fun fade(c: Int, a: Float) = (c and 0xFFFFFF) or ((a.coerceIn(0f, 1f) * 255).toInt() shl 24)
    fun mix(a: Int, b: Int, t: Float): Int { fun ch(s: Int) = ((a shr s and 255) + ((b shr s and 255) - (a shr s and 255)) * t).toInt() shl s
        return ch(16) or ch(8) or ch(0) or (255 shl 24) }
}

/** Drawing on a 1280 x 960 area, whatever the real screen is. */
class Gfx {
    lateinit var c: Canvas; private val f = Paint(Paint.ANTI_ALIAS_FLAG); private val s = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }; private val r = RectF(); val path = Path()
    private val reg = Typeface.create("sans-serif", Typeface.NORMAL); private val med = Typeface.create("sans-serif-medium", Typeface.NORMAL); private val t = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
    fun box(x: Float, y: Float, w: Float, h: Float, col: Int, rad: Float = 4f) { f.color = col; if (rad == 0f) c.drawRect(x, y, x + w, y + h, f) else { r.set(x, y, x + w, y + h); c.drawRoundRect(r, rad, rad, f) } }
    fun frame(x: Float, y: Float, w: Float, h: Float, col: Int, t: Float = 2f, rad: Float = 4f) { s.color = col; s.strokeWidth = t; r.set(x + t / 2, y + t / 2, x + w - t / 2, y + h - t / 2); c.drawRoundRect(r, rad, rad, s) }
    fun line(x: Float, y: Float, x2: Float, y2: Float, col: Int, t: Float = 2f) { s.color = col; s.strokeWidth = t; c.drawLine(x, y, x2, y2, s) }
    fun arc(x: Float, y: Float, rad: Float, a: Float, sweep: Float, col: Int, t: Float) { s.color = col; s.strokeWidth = t; r.set(x - rad, y - rad, x + rad, y + rad); c.drawArc(r, a, sweep, false, s) }
    fun dot(x: Float, y: Float, rad: Float, col: Int) { f.color = col; c.drawCircle(x, y, rad, f) }
    fun stroke(col: Int, t: Float = 3f) { s.color = col; s.strokeWidth = t; c.drawPath(path, s) }
    fun fill(col: Int) { f.color = col; c.drawPath(path, f) }
    fun width(x: String, size: Float, bold: Boolean = false): Float { t.textSize = size; t.typeface = if (bold) med else reg; return t.measureText(x) }
    /** [y] is the middle of the line. [al]: -1 left, 0 centre, 1 right. Text wider than [max] is shortened. */
    fun text(x0: String, x: Float, y: Float, size: Float = 22f, col: Int = Ink.TEXT, al: Int = -1, bold: Boolean = false, max: Float = 0f) { var q = x0; if (max > 0 && width(q, size, bold) > max) { while (q.length > 1 && width("$q…", size, bold) > max) q = q.dropLast(1); q = q.trimEnd() + "…" }; t.textSize = size; t.typeface = if (bold) med else reg; t.color = col; t.textAlign = if (al < 0) Paint.Align.LEFT else if (al == 0) Paint.Align.CENTER else Paint.Align.RIGHT; c.drawText(q, x, y + size * .355f, t) }
    fun panel(x: Float, y: Float, w: Float, h: Float, title: String = "", col: Int = Ink.ORANGE) { box(x, y, w, h, Ink.PANEL, 6f); if (title.isNotEmpty()) { dot(x + 18, y + 24, 6f, col); text(title, x + 34, y + 24, 22f, Ink.TEXT, bold = true) } }
    fun tri(x: Float, y: Float, rad: Float, dir: Int, col: Int) { path.rewind(); when (dir) { 0 -> { path.moveTo(x + rad, y); path.lineTo(x - rad * .7f, y - rad); path.lineTo(x - rad * .7f, y + rad) } 1 -> { path.moveTo(x, y + rad * .8f); path.lineTo(x - rad, y - rad * .6f); path.lineTo(x + rad, y - rad * .6f) } else -> { path.moveTo(x - rad, y); path.lineTo(x + rad * .7f, y - rad); path.lineTo(x + rad * .7f, y + rad) } }; path.close(); fill(col) }
}

/** Something on the page that can be reached with the D-pad and touched. */
abstract class Ctl(val key: String, val x: Float, val y: Float, val w: Float, val h: Float) {
    val cx get() = x + w / 2; val cy get() = y + h / 2
    fun has(px: Float, py: Float) = px >= x && px < x + w && py >= y && py < y + h
    abstract fun draw(g: Gfx, ui: Ui, focus: Boolean)
    /** [turns]: the right stick and A + left/right change it. [grid]: A goes inside and the D-pad then belongs to it. */
    open val turns = false; open val grid = false; open val focusable = true
    open fun press(ui: Ui) {}
    /** [d] counts coarse steps and can be a fraction. */
    open fun turn(ui: Ui, d: Float) {}
    open fun alt(ui: Ui) {}
    open fun down(ui: Ui, px: Float, py: Float, id: Int) {}
    open fun move(ui: Ui, px: Float, py: Float, id: Int) {}
    open fun up(ui: Ui, px: Float, py: Float, id: Int, inside: Boolean) { if (inside) press(ui) }
    /** Buttons while inside a [grid]; true when used. */
    open fun act(ui: Ui, a: Act, down: Boolean, repeat: Boolean) = false
    open fun hints(ui: Ui): String = if (turns) "A  edit    R-stick  turn    X  reset" else "A  select"
    protected fun ring(g: Gfx, ui: Ui, focus: Boolean, rad: Float = 6f) { if (focus) g.frame(x - 2, y - 2, w + 4, h + 4, if (ui.editing) Ink.GREEN else Ink.ORANGE, if (ui.editing) 4f else 3f, rad) }
}

open class Button(key: String, x: Float, y: Float, w: Float, h: Float, val text: () -> String, val on: () -> Boolean = { false }, val color: Int = Ink.ORANGE, val size: Float = 22f, val onAlt: (() -> Unit)? = null, val go: () -> Unit) : Ctl(key, x, y, w, h) {
    override fun draw(g: Gfx, ui: Ui, focus: Boolean) { val o = on(); g.box(x, y, w, h, if (o) color else if (ui.touching(this)) Ink.LINE else Ink.RAISED); g.text(text(), cx, cy, size, if (o) Ink.DARK else Ink.TEXT, 0, true, w - 10); ring(g, ui, focus) }
    override fun press(ui: Ui) = go()
    override fun alt(ui: Ui) { onAlt?.invoke() }
}

/** A value of the project. Draws as a knob, a drop-down or a switch, depending on what it is. */
open class Param(val b: Int, val id: Int, x: Float, y: Float, w: Float, h: Float, val label: String? = null, val color: Int = Ink.BLUE, key: String = "p$b.$id") : Ctl(key, x, y, w, h) {
    override val turns = true; private var acc = 0f; private var ly = 0f; private var lx = 0f; private var moved = 0f; private var tapAt = 0L; private var tapY = 0f
    fun spec(ui: Ui) = ui.s.spec(b, id)
    override fun turn(ui: Ui, d: Float) { val sp = spec(ui); val v = ui.s.get(b, id); if (sp.whole) { acc += d * if (abs(d) >= 1) 1f else .3f; val n = acc.toInt(); if (n != 0) { acc -= n; ui.s.set(b, id, v + n) } } else ui.s.set(b, id, v + d * (sp.max - sp.min) / if (ui.fine) 400 else 50) }
    override fun alt(ui: Ui) = ui.s.reset(b, id)
    override fun press(ui: Ui) { val sp = spec(ui); if (sp.names != null) { if (sp.names.size == 2) ui.s.set(b, id, if (ui.s.get(b, id) > .5f) 0f else 1f) else ui.menu(label ?: sp.name, sp.names, ui.s.get(b, id).roundToInt()) { ui.s.set(b, id, it.toFloat()) } } }
    override fun down(ui: Ui, px: Float, py: Float, id: Int) { lx = px; ly = py; moved = 0f; acc = 0f }
    override fun move(ui: Ui, px: Float, py: Float, id: Int) { val sp = spec(ui); val d = (ly - py) + (px - lx) * .6f; moved += abs(ly - py) + abs(px - lx); lx = px; ly = py; if (moved < 8) return; if (sp.names != null && sp.names.size > 2 || !sp.whole || sp.names == null) { val range = sp.max - sp.min; if (sp.whole) { acc += d / max(14f, 260 / range); val n = acc.toInt(); if (n != 0) { acc -= n; ui.s.set(b, this.id, ui.s.get(b, this.id) + n) } } else ui.s.set(b, this.id, ui.s.get(b, this.id) + d * range / if (ui.fine) 1800 else 320) } }
    override fun up(ui: Ui, px: Float, py: Float, id: Int, inside: Boolean) { if (moved < 8 && inside) { val sp = spec(ui); if (sp.names != null) press(ui) else { val now = System.currentTimeMillis(); if (now - tapAt < 320 && abs(py - tapY) < 40) { ui.s.reset(b, this.id); tapAt = 0 } else { tapAt = now; tapY = py } } } }
    override fun hints(ui: Ui) = spec(ui).let { if (it.names != null) "A  choose    R-stick  change    X  reset" else "A + L/R or R-stick  turn    Y  fine    X  reset" }
    override fun draw(g: Gfx, ui: Ui, focus: Boolean) {
        val sp = spec(ui); val v = ui.s.shown(b, id); val auto = ui.s.automated(b, id); val name = label ?: sp.name; val hot = focus || ui.touching(this)
        if (sp.names != null && sp.names.size == 2) { g.text(name, cx, y + 16, 20f, Ink.DIM, 0, max = w); val o = v > .5f; val bh = min(44f, h - 34); val by = y + 30 + (h - 34 - bh) / 2; g.box(x + 6, by, w - 12, bh, if (o) Ink.ORANGE else Ink.WELL); g.text(sp.names[v.roundToInt().coerceIn(0, 1)], cx, by + bh / 2, 21f, if (o) Ink.DARK else Ink.DIM, 0, true) }
        else if (sp.names != null) { g.text(name, cx, y + 16, 20f, Ink.DIM, 0, max = w); val bh = min(48f, h - 34); val by = y + 30 + (h - 34 - bh) / 2; g.box(x + 4, by, w - 8, bh, Ink.WELL); g.frame(x + 4, by, w - 8, bh, Ink.LINE, 1.5f); g.text(sp.text(v), x + 14, by + bh / 2, 21f, Ink.TEXT, -1, true, w - 46); g.tri(x + w - 20, by + bh / 2, 7f, 1, Ink.DIM) }
        else { // knob
            g.text(name, cx, y + 15, 20f, if (hot) Ink.TEXT else Ink.DIM, 0, max = w + 4); val r = min(w * .3f, (h - 58) / 2).coerceAtMost(36f); val ky = y + 32 + r; val n = sp.norm(v).coerceIn(0f, 1f); val col = if (auto) Ink.RED else color
            g.arc(cx, ky, r, 135f, 270f, 0xFF0E0E0E.toInt(), 7f); if (sp.bipolar) { val z = sp.norm(0f); g.arc(cx, ky, r, 135 + 270 * min(z, n), 270 * abs(n - z), col, 7f) } else if (n > 0) g.arc(cx, ky, r, 135f, 270 * n, col, 7f)
            val a = Math.toRadians((135 + 270 * n).toDouble()); val ca = cos(a).toFloat(); val sa = sin(a).toFloat(); g.line(cx + ca * r * .25f, ky + sa * r * .25f, cx + ca * (r - 1), ky + sa * (r - 1), Ink.TEXT, 4f); if (auto) g.dot(x + w / 2 + r * .75f + 8, y + 36, 5f, Ink.RED); g.text(sp.text(v), cx, ky + r + 15, 20f, if (hot) Ink.ORANGE else Ink.TEXT, 0, max = w + 6)
        }
        ring(g, ui, focus)
    }
}

/** A number or choice that is not part of a track, such as the tempo. */
class Field(key: String, x: Float, y: Float, w: Float, h: Float, val label: String, val text: () -> String, val open: (() -> Unit)? = null, val reset: (() -> Unit)? = null, val change: (Float) -> Unit) : Ctl(key, x, y, w, h) {
    override val turns = true; private var ly = 0f; private var acc = 0f; private var moved = 0f; private var q = 0f
    override fun turn(ui: Ui, d: Float) { if (abs(d) >= 1) change(if (ui.fine) d * .1f else d) else { q += d * .35f; val n = q.toInt(); if (n != 0) { q -= n; change(n.toFloat()) } } }
    override fun press(ui: Ui) { open?.invoke() }
    override fun alt(ui: Ui) { reset?.invoke() }
    override fun down(ui: Ui, px: Float, py: Float, id: Int) { ly = py - px * .6f; acc = 0f; moved = 0f }
    override fun move(ui: Ui, px: Float, py: Float, id: Int) { val k = py - px * .6f; moved += abs(k - ly); acc += (ly - k) / 16; ly = k; if (moved < 10) return; val n = acc.toInt(); if (n != 0) { acc -= n; change(n.toFloat()) } }
    override fun up(ui: Ui, px: Float, py: Float, id: Int, inside: Boolean) { if (moved < 10 && inside) press(ui) }
    override fun draw(g: Gfx, ui: Ui, focus: Boolean) { g.box(x, y, w, h, Ink.WELL); g.frame(x, y, w, h, Ink.LINE, 1.5f); if (label.isEmpty()) { g.text(text(), cx - if (open != null) 8 else 0, cy, 22f, Ink.TEXT, 0, true, w - if (open != null) 38 else 10); if (open != null) g.tri(x + w - 14, cy, 6f, 1, Ink.DIM) } else { g.text(label, x + 10, cy, 19f, Ink.DIM); g.text(text(), x + w - if (open != null) 30 else 10, cy, 22f, Ink.TEXT, 1, true, w - 46 - g.width(label, 19f)) }; if (open != null && label.isNotEmpty()) g.tri(x + w - 16, cy, 6f, 1, Ink.DIM); ring(g, ui, focus) }
}

/** One screen of the app. */
abstract class Page(val name: String, val ui: Ui) {
    val s get() = ui.s; val g get() = ui.g; var ctls: List<Ctl> = emptyList(); var focus = ""; protected var out = ArrayList<Ctl>()
    /** 0 = no track row, 1 = the eight tracks, 2 = tracks, returns and master. */
    open val tracks = 1; val top get() = if (tracks == 0) 138f else 198f
    protected fun <T : Ctl> add(c: T): T { out.add(c); return c }
    protected abstract fun build()
    fun layout() { out = ArrayList(); build(); ctls = out; if (ctls.none { it.key == focus }) focus = ctls.firstOrNull { it.focusable }?.key ?: "" }
    /** Drawn under the controls. */
    open fun back() {}
    open fun over() {}
    open fun enter() {}
    open fun leave() {}
    open fun act(a: Act, down: Boolean) = false
    fun dark(x: Float, y: Float, w: Float, h: Float) { g.box(x, y, w, h, Ink.WELL); g.frame(x, y, w, h, Ink.LINE, 1.5f) }
}

@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class Ui(ctx: Context, val s: Studio) : View(ctx), Input.Target {
    companion object { const val W = 1280f; const val H = 960f }
    val g = Gfx(); val input = Input(s.prefs).also { it.target = this }; var onImport: (Int) -> Unit = {}; var onOpenFile: () -> Unit = {}; var onSaveFile: () -> Unit = {}
    override var playMode = false; private set; var fine = false; private set; var editing = false; private set; var inside = false; private set
    private val pages = listOf(ClipsPage(this), SongPage(this), NotesPage(this), PadsPage(this), SoundPage(this), FxPage(this), MixerPage(this), TapePage(this), IdeasPage(this), SetupPage(this)); var at = 0; private set; val page get() = pages[at]
    var menu: Menu? = null; private set; /** The last question for a text. */ var typing: Pair<EditText, AlertDialog>? = null; private set; private var version = -1; private var barFocus = ""; private var bar: List<Ctl> = emptyList(); private val touch = HashMap<Int, Ctl>(); private var okUsed = false; private var okHeld = false
    private var sc = 1f; private var ox = 0f; private var oy = 0f; private var last = 0L; private var wake = 0L; var clock = 0L; private set

    init { isFocusable = true; isFocusableInTouchMode = true; defaultFocusHighlightEnabled = false; keepScreenOn = true; bar() ; relayout() }
    fun relayout() { version = s.version; page.layout() }
    fun poke() { wake = System.currentTimeMillis() + 1500 }
    fun touching(c: Ctl) = touch.values.any { it === c || it.key == c.key }
    val focused: Ctl? get() = if (barFocus.isNotEmpty()) bar.firstOrNull { it.key == barFocus } else page.ctls.firstOrNull { it.key == page.focus }
    fun focus(c: Ctl) { if (c in bar) barFocus = c.key else { barFocus = ""; page.focus = c.key }; editing = false; if (!c.grid) inside = false }
    fun enterGrid() { if (focused?.grid == true) inside = true }
    fun goto(name: String) { val i = pages.indexOfFirst { it.name == name }; if (i >= 0) open(i) }
    private fun open(i: Int) { val n = (i + pages.size) % pages.size; if (n == at) return; page.leave(); s.hush(); at = n; barFocus = ""; editing = false; inside = false; if (page.tracks == 1 && s.bus >= TRACKS) s.bus = s.track; page.enter(); relayout(); focused?.let { if (it.grid) inside = true } }
    fun pickBus(b: Int) { s.allUp(); s.bus = b; relayout(); focused?.let { if (!it.grid) inside = false } }
    fun togglePlay() { playMode = !playMode; input.clear(); s.allUp(); fine = false; okHeld = false; s.say(if (playMode) "Play mode: buttons play ${if (s.t.drum) "pads" else "notes"}" else "Buttons move around again") }

    // ---- menus and questions ----
    class Menu(val title: String, val items: List<String>, var sel: Int, val current: Int, val pick: (Int) -> Unit) { val cols = if (items.size <= 7) 1 else if (items.size <= 16) 2 else 3; val rows = (items.size + cols - 1) / cols; val seen = min(rows, 11); var top = 0; val cw = if (cols == 1) 440f else 340f; val rh = 60f; val w = cols * cw + 32; val h = seen * rh + 88; val x = (W - w) / 2; val y = (H - h) / 2; fun show() { val r = sel % rows; top = top.coerceIn(max(0, r - seen + 1), r); top = top.coerceIn(0, rows - seen) } }
    /** A list to choose from; entries run down each column. */
    fun menu(title: String, items: List<String>, current: Int = -1, pick: (Int) -> Unit) { if (items.isEmpty()) return; menu = Menu(title, items, max(0, current), current, pick).also { it.show() }; touch.clear(); editing = false }
    fun ask(q: String, yes: String, f: () -> Unit) = menu(q, listOf("Cancel", yes)) { if (it == 1) f() }
    fun type(title: String, text: String, done: (String) -> Unit) { input.clear(); val e = EditText(context).apply { setText(text); setSelectAllOnFocus(true); filters = arrayOf(InputFilter.LengthFilter(32)); setSingleLine() }; typing = e to AlertDialog.Builder(context, android.R.style.Theme_Material_Dialog_Alert).setTitle(title).setView(e).setPositiveButton("OK") { _, _ -> e.text.toString().trim().takeIf { it.isNotEmpty() }?.let(done) }.setNegativeButton("Cancel", null).setOnDismissListener { typing = null }.show() }

    // ---- top bar ----
    private fun bar() {
        val y = 8f; val h = 52f
        bar = listOf(
            object : Button("play", 8f, y, 84f, h, { "" }, { s.live.playing }, Ink.GREEN, go = { s.toggle() }) { override fun draw(g: Gfx, ui: Ui, focus: Boolean) { super.draw(g, ui, focus); if (s.live.playing) g.box(cx - 10, cy - 10, 20f, 20f, Ink.DARK, 2f) else g.tri(cx, cy, 13f, 0, Ink.GREEN) } },
            object : Button("rec", 98f, y, 70f, h, { "" }, { s.rec }, Ink.RED, go = { s.toggleRec() }) { override fun draw(g: Gfx, ui: Ui, focus: Boolean) { super.draw(g, ui, focus); g.dot(cx, cy, 11f, if (s.rec) Ink.DARK else Ink.RED) } },
            Field("bpm", 176f, y, 130f, h, "", { "%.1f".format(s.p.bpm) + " bpm" }, reset = { s.setBpm(120f) }) { s.setBpm(s.p.bpm + it) },
            Field("swing", 312f, y, 130f, h, "Swing", { "${(s.p.swing * 100).roundToInt()}" }, reset = { s.setSwing(0f) }) { s.setSwing(s.p.swing + it * .02f) },
            Button("metro", 448f, y, 76f, h, { "Click" }, { s.metro }, Ink.BLUE, 20f) { s.setMetro(!s.metro) },
            Button("song", 530f, y, 96f, h, { if (s.p.songMode) "SONG" else "CLIPS" }, { s.p.songMode }, Ink.BLUE, 20f) { s.setSong(!s.p.songMode) },
            Button("undo", 850f, y, 84f, h, { "Undo" }, size = 20f) { s.undo() }, Button("redo", 940f, y, 84f, h, { "Redo" }, size = 20f) { s.redo() },
            Button("mode", 1030f, y, 142f, h, { if (playMode) "PLAY MODE" else "Play mode" }, { playMode }, Ink.YELLOW, 20f) { togglePlay() })
    }
    private fun drawBar() {
        g.box(0f, 0f, W, 68f, 0xFF232323.toInt(), 0f); for (c in bar) c.draw(g, this, barFocus == c.key)
        val t = s.live.pos.toInt(); val b = Math.floorDiv(t, BAR); g.box(636f, 8f, 204f, 52f, Ink.WELL); g.text("${if (b < 0) "-1" else b + 1}", 708f, 34f, 27f, if (b < 0) Ink.RED else Ink.TEXT, 1, true); g.text(".  ${Math.floorMod(t, BAR) / PPQ + 1}  .  ${Math.floorMod(t, PPQ) / STEP + 1}", 714f, 34f, 27f, Ink.TEXT, -1, true)
        val l = s.live.load; g.text("CPU", 1182f, 22f, 16f, Ink.DIM); g.text("${(l * 100).roundToInt()}%", 1272f, 22f, 18f, if (l > .8f) Ink.RED else Ink.TEXT, 1); val m = max(s.live.peak(MASTER, 0), s.live.peak(MASTER, 1)); g.box(1182f, 40f, 90f, 12f, Ink.WELL, 2f); g.box(1182f, 40f, 90 * level(m), 12f, if (m > .97f) Ink.RED else Ink.GREEN, 2f)
        val w = W / pages.size; g.box(0f, 68f, W, 62f, 0xFF1F1F1F.toInt(), 0f); pages.forEachIndexed { i, p -> val on = i == at; if (on) { g.box(i * w, 68f, w, 62f, Ink.BG, 0f); g.box(i * w, 68f, w, 4f, Ink.ORANGE, 0f) }; g.text(p.name, i * w + w / 2, 100f, 21f, if (on) Ink.TEXT else Ink.DIM, 0, true) }
        if (page.tracks > 0) { val n = busCount(); val tw = W / n; for (i in 0 until n) { val b2 = bus(i); val c = color(b2); val on = s.bus == b2; val x = i * tw + 3; g.box(x, 134f, tw - 6, 54f, if (on) c else Ink.PANEL); if (!on) g.box(x, 134f, 6f, 54f, c, 2f); g.text(s.p.busName(b2), x + 14, 161f, 20f, if (on) Ink.DARK else Ink.TEXT, -1, true, tw - 34); val q = max(s.live.peak(b2, 0), s.live.peak(b2, 1)); g.box(x + 12, 181f, (tw - 30) * level(q), 4f, if (on) Ink.DARK else c, 1f) } }
    }
    private fun busCount() = if (page.tracks == 2) BUSES else TRACKS
    private fun bus(i: Int) = when (i) { in 0 until TRACKS -> i; 8 -> RET_A; 9 -> RET_B; else -> MASTER }
    fun color(b: Int) = if (b < TRACKS) Ink.TRACK[s.p.tracks[b].color % 16] else if (b == MASTER) Ink.ORANGE else 0xFF9AA5B0.toInt()
    fun level(x: Float) = if (x < .001f) 0f else ((20 * log10(x) + 54) / 54).coerceIn(0f, 1f)

    // ---- frame ----
    fun frame() {
        clock = System.currentTimeMillis(); s.frame(); input.frame(clock); val dt = min(.05f, (clock - last) / 1000f); last = clock
        if (input.turn != 0f && menu == null) { poke(); val a = abs(input.turn); val d = sign(input.turn) * a * a * 55 * dt; val c = focused; if (c != null) { if (c.turns || c.grid) c.turn(this, d) } }
        if (version != s.version) relayout(); if (clock < wake || s.live.playing || s.live.voices > 0 || s.live.peak(MASTER, 0) > .002f || s.showing || s.busy != null || clock % 500 < 20) invalidate()
    }
    override fun onSizeChanged(w: Int, h: Int, a: Int, b: Int) { sc = min(w / W, h / H); ox = (w - W * sc) / 2; oy = (h - H * sc) / 2 }
    override fun onDraw(c: Canvas) {
        c.drawColor(Ink.BG); c.save(); c.translate(ox, oy); c.scale(sc, sc); c.clipRect(0f, 0f, W, H); g.c = c; if (version != s.version) relayout()
        page.back(); val f = if (barFocus.isEmpty()) focused else null; for (x in page.ctls) if (x !== f) x.draw(g, this, false); f?.draw(g, this, true); page.over(); drawBar(); hints(); menu?.let { draw(it) }; c.restore()
    }
    private fun hints() {
        g.box(0f, 918f, W, 42f, 0xFF232323.toInt(), 0f); val b = s.busy; val (m, col) = when { b != null -> "Exporting ${(b.progress * 100).roundToInt()}%   (SETUP > Cancel)" to Ink.BLUE; s.showing -> s.message to Ink.ORANGE; menu != null -> "D-pad  move    A  choose    B  close" to Ink.DIM; playMode -> "PLAY MODE    D-pad, A B X Y, L R play    L3 R3  octave    L-stick + R-stick  knobs    SELECT  leave" to Ink.YELLOW; editing -> "LEFT / RIGHT  change    Y  fine    A or B  done" to Ink.GREEN; else -> ((focused?.hints(this) ?: "") + if (inside) "    B  leave" else "    L1 R1  page    L2 R2  track    SELECT  play mode") to Ink.DIM }; g.text(m, 16f, 939f, 20f, col, max = 1250f)
    }
    private fun draw(m: Menu) {
        g.box(0f, 0f, W, H, 0xB0000000.toInt(), 0f); g.box(m.x, m.y, m.w, m.h, 0xFF303030.toInt(), 10f); g.frame(m.x, m.y, m.w, m.h, Ink.LINE, 2f, 10f); g.text(m.title, m.x + 24, m.y + 34, 25f, Ink.TEXT, -1, true, m.w - 48)
        for (i in m.items.indices) { val r = i % m.rows - m.top; if (r !in 0 until m.seen) continue; val x = m.x + 16 + i / m.rows * m.cw; val y = m.y + 64 + r * m.rh; val on = i == m.sel; g.box(x + 3, y + 3, m.cw - 6, m.rh - 6, if (on) Ink.ORANGE else Ink.RAISED); if (i == m.current) g.dot(x + 20, y + m.rh / 2, 6f, if (on) Ink.DARK else Ink.ORANGE); g.text(m.items[i], x + 36, y + m.rh / 2, 23f, if (on) Ink.DARK else Ink.TEXT, -1, true, m.cw - 54) }
        if (m.rows > m.seen) { val th = m.seen * m.rh; g.box(m.x + m.w - 10, m.y + 64 + th * m.top / m.rows, 5f, th * m.seen / m.rows, Ink.DIM, 2f) }
    }

    // ---- buttons ----
    override fun act(a: Act, down: Boolean, repeat: Boolean) {
        poke(); if (a == Act.FINE) fine = down; val m = menu
        if (m != null) { if (!down) return; when (a) { Act.UP, Act.DOWN -> { val n = m.items.size; m.sel = (m.sel + if (a == Act.DOWN) 1 else n - 1) % n } Act.LEFT, Act.RIGHT -> { val q = m.sel + if (a == Act.RIGHT) m.rows else -m.rows; if (q >= 0 && m.cols > 1) m.sel = min(q, m.items.size - 1).let { if (a == Act.RIGHT && it / m.rows == m.sel / m.rows) m.sel else it } } Act.OK -> { menu = null; m.pick(m.sel); relayout(); return } Act.BACK, Act.MODE -> menu = null; else -> {} }; m.show(); return }
        if (down && !repeat) when (a) { Act.PAGE_L -> { open(at - 1); return } Act.PAGE_R -> { open(at + 1); return } Act.PLAY -> { s.toggle(); return } Act.MODE -> { togglePlay(); return } Act.REC -> { s.toggleRec(); return } Act.UNDO -> { s.undo(); return }
            Act.TRACK_L, Act.TRACK_R -> { val n = if (page.tracks == 0) TRACKS else busCount(); val i = (0 until n).firstOrNull { bus(it) == s.bus } ?: 0; pickBus(bus((i + if (a == Act.TRACK_R) 1 else n - 1) % n)); return } else -> {} }
        val c = focused; if (c != null && c.grid && inside && barFocus.isEmpty()) { if (c.act(this, a, down, repeat)) return; if (a == Act.BACK && down) { inside = false; return } }
        if (page.act(a, down)) return
        if (a == Act.OK) {
            if (c == null) return
            if (!down) { if (okHeld && !okUsed) { if (editing) editing = false else if (c is Param && c.spec(this).names != null || c is Field && c.open != null) c.press(this) else editing = true }; okHeld = false; return }
            if (c.grid) inside = true else if (c.turns) { okHeld = true; okUsed = false } else { c.press(this); if (version != s.version) relayout() }; return
        }
        if (!down) return; val d = if (a == Act.RIGHT) 1f else -1f
        if (c != null && c.turns && (okHeld || editing)) { when (a) { Act.LEFT, Act.RIGHT -> { okUsed = true; c.turn(this, d); return } Act.BACK -> { editing = false; return } Act.ALT -> { c.alt(this); return } Act.UP, Act.DOWN -> if (okHeld) return; else -> {} } }
        when (a) { Act.UP, Act.DOWN, Act.LEFT, Act.RIGHT -> go(a); Act.ALT -> { c?.alt(this); if (version != s.version) relayout() } Act.BACK -> if (barFocus.isNotEmpty()) barFocus = ""; else -> {} }
    }
    /** Moves to the nearest control in a direction; things straight ahead win over things to the side. */
    private fun go(a: Act) {
        editing = false; val all = bar + page.ctls.filter { it.focusable }; val f = focused ?: run { page.ctls.firstOrNull { it.focusable }?.let { focus(it) }; return }; var best: Ctl? = null; var cost = Float.MAX_VALUE
        for (c in all) { if (c === f) continue; val along: Float; val gap: Float; val off: Float
            if (a == Act.LEFT || a == Act.RIGHT) { along = if (a == Act.RIGHT) c.x - (f.x + f.w) else f.x - (c.x + c.w); gap = max(0f, max(c.y - (f.y + f.h), f.y - (c.y + c.h))); off = abs(c.cy - f.cy) } else { along = if (a == Act.DOWN) c.y - (f.y + f.h) else f.y - (c.y + c.h); gap = max(0f, max(c.x - (f.x + f.w), f.x - (c.x + c.w))); off = abs(c.cx - f.cx) }
            if (along < -12) continue; if ((a == Act.LEFT || a == Act.RIGHT) && gap > 0) continue; val k = max(0f, along) + gap * 2.2f + off * .25f; if (k < cost) { cost = k; best = c } }
        best?.let { focus(it) }
    }
    override fun pad(i: Int, down: Boolean) { poke(); if (i < Input.PADS_ON) { if (down) s.padDown(100 + i, i) else s.padUp(100 + i) } else if (down) { val d = if (i == Input.PADS_ON) -1 else 1; if (!s.t.drum) { s.t.octave = (s.t.octave + d).coerceIn(0, 7); s.say("Octave ${s.t.octave}") } } }

    // ---- touch ----
    override fun onTouchEvent(e: MotionEvent): Boolean {
        poke(); input.touched(); val i = e.actionIndex; val id = e.getPointerId(i); fun px(k: Int) = (e.getX(k) - ox) / sc
        fun py(k: Int) = (e.getY(k) - oy) / sc
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val x = px(i); val y = py(i); val m = menu
                if (m != null) { if (e.actionMasked == MotionEvent.ACTION_DOWN) { menuY = y; menuTop = m.top; menuMoved = false; menuDown = true }; return true }
                if (y in 68f..130f && x in 0f..W) { open((x / (W / pages.size)).toInt().coerceIn(0, pages.size - 1)); return true }
                if (page.tracks > 0 && y in 131f..190f) { val n = busCount(); pickBus(bus((x / (W / n)).toInt().coerceIn(0, n - 1))); return true }
                val c = (bar + page.ctls.asReversed()).firstOrNull { it.has(x, y) } ?: return true; touch[id] = c; if (c.focusable) { focus(c); if (c.grid) inside = true }; c.down(this, x, y, id)
            }
            MotionEvent.ACTION_MOVE -> { val m = menu; if (m != null) { if (menuDown && m.rows > m.seen) { val n = menuTop + ((menuY - py(0)) / m.rh).roundToInt(); if (n != m.top) { m.top = n.coerceIn(0, m.rows - m.seen); menuMoved = true } } } else for (k in 0 until e.pointerCount) touch[e.getPointerId(k)]?.move(this, px(k), py(k), e.getPointerId(k)) }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val x = px(i); val y = py(i); val m = menu
                if (m != null) { if (!menuDown || menuMoved) { menuDown = false; return true }; menuDown = false; if (x < m.x || x > m.x + m.w || y < m.y || y > m.y + m.h) { menu = null; return true }; val r = ((y - m.y - 64) / m.rh).let { floor(it).toInt() }; val cc = ((x - m.x - 16) / m.cw).toInt(); val k = cc * m.rows + r + m.top; if (r in 0 until m.seen && cc in 0 until m.cols && k in m.items.indices) { menu = null; m.pick(k); relayout() }; return true }
                touch.remove(id)?.let { it.up(this, x, y, id, it.has(x, y)) }; if (version != s.version) relayout()
            }
            MotionEvent.ACTION_CANCEL -> { for ((k, c) in touch.toMap()) c.up(this, -1f, -1f, k, false); touch.clear(); s.allUp() }
        }; return true
    }
    private var menuY = 0f; private var menuTop = 0; private var menuMoved = false; private var menuDown = false
    override fun onKeyDown(c: Int, e: KeyEvent) = input.key(e) || super.onKeyDown(c, e)
    override fun onKeyUp(c: Int, e: KeyEvent) = input.key(e) || super.onKeyUp(c, e)
    override fun onGenericMotionEvent(e: MotionEvent) = input.motion(e) || super.onGenericMotionEvent(e)
}
