package app.soundpad

import android.graphics.Color
import kotlin.math.*

/** Makers for chords, melodies, bass lines and grooves. Results can be heard before they go into a clip. */
class IdeasPage(ui: Ui) : Page("IDEAS", ui) {
    private var tab = 0; private var made: List<Note> = emptyList(); private var bars = 4; private var seed = 1; private var hear = false
    private var style = 0; private var type = -1; private var rhythm = 0; private var open = false; private var oct = 3; private var dens = .55f; private var leap = .35f; private var rep = .75f; private var moct = 4; private var bstyle = 0; private var boct = 1; private var groove = 0; private var busy = .5f
    private val TABS = listOf("Chords", "Melody", "Bass", "Groove")
    private fun make() { val p = s.p; made = when (tab) { 0 -> { bars = p.chords.size; Theory.chordNotes(p.chords, rhythm, p.root, p.sc, oct, open) } 1 -> Theory.melody(p.chords, bars, dens, leap, rep, moct, p.root, p.sc, seed); 2 -> Theory.bass(p.chords, bars, bstyle, boct, p.root, p.sc, seed); else -> Theory.drums(groove, bars, busy, seed) }; if (hear) send() }
    private fun send() = s.preview(Clip(bars * BAR, ArrayList(made.map { it.copy() })))
    private fun roll() { seed = kotlin.random.Random.nextInt(1, 100000); if (tab == 0) { s.mark(); s.p.chords = Theory.progression(style, s.p.chords.size, type, s.p.sc, seed) }; make() }
    private fun fits() = s.t.drum == (tab == 3)
    private fun listen(on: Boolean) { if (on && !fits()) { s.say(if (tab == 3) "Choose a drum track for grooves (L2 / R2)" else "Choose a synth track for notes (L2 / R2)"); return }; hear = on; if (on) send() else s.preview(null) }
    private fun write() { if (!fits()) { listen(true); return }; val k = s.slot[s.track]; fun go() { hear = false; s.putClip(s.track, k, Clip(bars * BAR, ArrayList(made.map { it.copy() }))); s.say("Written to ${s.t.name}, scene ${k + 1}"); if (s.live.playing && !s.p.songMode) s.launch(s.track, k) }; if (s.clip?.notes?.isNotEmpty() == true) ui.menu("Scene ${k + 1} already has notes", listOf("Replace them", "Use the next empty scene", "Cancel")) { when (it) { 0 -> go(); 1 -> { val e = s.t.clips.indexOfFirst { c -> c == null }; if (e < 0) s.say("No empty scene left") else { if (hear) listen(false); s.slot[s.track] = e; s.putClip(s.track, e, Clip(bars * BAR, ArrayList(made.map { q -> q.copy() }))); s.say("Written to scene ${e + 1}") } } } } else go() }
    private fun num(k: String, x: Float, y: Float, w: Float, l: String, t: () -> String, open: (() -> Unit)? = null, f: (Int) -> Unit) = add(Field(k, x, y, w, 60f, l, t, open = open) { f(it.roundToInt()); make() })
    private fun pick(k: String, x: Float, y: Float, w: Float, l: String, names: List<String>, get: () -> Int, set: (Int) -> Unit) = num(k, x, y, w, l, { names[get()] }, { ui.menu(l, names, get()) { set(it); make() } }) { set(Math.floorMod(get() + it, names.size)) }
    private fun pct(k: String, x: Float, y: Float, w: Float, l: String, get: () -> Float, set: (Float) -> Unit) = num(k, x, y, w, l, { "${(get() * 100).roundToInt()}%" }) { set((get() + it * .05f).coerceIn(0f, 1f)) }

    override fun build() {
        TABS.forEachIndexed { i, n -> add(Button("tab$i", 8f + i * 168, 198f, 162f, 54f, { n }, { tab == i }) { if (hear) listen(false); tab = i; make(); ui.relayout() }) }
        num("root", 690f, 198f, 130f, "Key", { Theory.NAMES[s.p.root] }) { s.mark("key"); s.p.root = Math.floorMod(s.p.root + it, 12) }; pick("scale", 828f, 198f, 290f, "Scale", Theory.SCALES.map { it.name }, { s.p.scale }) { s.mark("key"); s.p.scale = it }; add(Button("lock", 1126f, 198f, 146f, 60f, { "Lock" }, { s.p.lock }, Ink.GREEN) { s.mark(); s.p.lock = !s.p.lock; s.say(if (s.p.lock) "Pads and piano roll stay in the scale" else "All twelve notes") })
        val row = 276f
        when (tab) {
            0 -> { pick("style", 20f, row, 300f, "Style", Theory.STYLES.map { it.name }, { style }) { style = it; s.mark("style"); s.p.chords = Theory.progression(style, s.p.chords.size, type, s.p.sc, seed) }; pick("type", 328f, row, 260f, "Colour", listOf("By style") + Theory.CHORDS, { type + 1 }) { type = it - 1; s.mark("type"); s.p.chords = s.p.chords.map { c -> c.copy(type = if (type < 0) Theory.STYLES[style].type else type) } }; pick("rhy", 596f, row, 240f, "Rhythm", Theory.RHYTHMS, { rhythm }) { rhythm = it }; pick("open", 844f, row, 220f, "Voicing", listOf("Close", "Open"), { if (open) 1 else 0 }) { open = it == 1 }; num("oct", 1072f, row, 188f, "Octave", { "$oct" }) { oct = (oct + it).coerceIn(1, 6) }
                val n = s.p.chords.size; val card = 1240f / max(4, min(n, 8)); for (i in 0 until min(n, 8)) add(object : Ctl("ch$i", 20 + i * card, 356f, card - 8, 150f) { override val turns = true; private var acc = 0f; private var ly = 0f; private var mv = false
                    override fun draw(g: Gfx, ui: Ui, focus: Boolean) { val c = s.p.chords.getOrNull(i) ?: return; val on = s.live.playing && hear && (s.live.clipPos(s.track) / BAR).toInt() % n == i; g.box(x, y, w, h, if (on) Ink.ORANGE else Ink.RAISED, 8f); g.text(Theory.chordName(c, s.p.root, s.p.sc), cx, cy - 12, if (w < 180) 28f else 36f, if (on) Ink.DARK else Ink.TEXT, 0, true, w - 12); g.text(Theory.roman(c, s.p.sc), cx, cy + 30, 22f, if (on) Ink.DARK else Ink.DIM, 0); g.text("bar ${i + 1}", x + 12, y + 20, 17f, if (on) Ink.DARK else Ink.FAINT); ring(g, ui, focus, 10f) }
                    private fun set(c: Chord) { s.mark("chord$i"); s.p.chords = s.p.chords.toMutableList().also { it[i] = c }; make(); if (!s.live.playing && !s.t.drum) s.blip(Theory.chord(c, s.p.root, s.p.sc, oct), .7f, 500) }
                    override fun turn(ui: Ui, d: Float) { acc += if (abs(d) >= 1) d else d * .2f; val q = acc.toInt(); if (q != 0) { acc -= q; val c = s.p.chords[i]; set(c.copy(degree = Math.floorMod(c.degree + q, 7))) } }
                    override fun press(ui: Ui) { val minor = 3 in Theory.full(s.p.sc).steps; val prev = s.p.chords.getOrNull(i - 1); val good = if (prev == null) listOf(0, 5, 3) else Theory.nextChords(prev.degree, minor); val order = good + (0..6).filter { it !in good }; val now = s.p.chords[i]; ui.menu(if (prev == null) "First chord" else "After ${Theory.chordName(prev, s.p.root, s.p.sc)}, best first", order.map { d -> Theory.chordName(Chord(d, now.type), s.p.root, s.p.sc) + "   " + Theory.roman(Chord(d), s.p.sc) + if (d in good.take(2)) "   *" else "" } + Theory.CHORDS.map { "Make it: $it" }, order.indexOf(now.degree)) { k -> set(if (k < 7) now.copy(degree = order[k]) else now.copy(type = k - 7)) } }
                    override fun down(ui: Ui, px: Float, py: Float, id: Int) { ly = py; mv = false }; override fun move(ui: Ui, px: Float, py: Float, id: Int) { if (abs(ly - py) > 30) { turn(ui, if (ly > py) 1f else -1f); ly = py; mv = true } }; override fun up(ui: Ui, px: Float, py: Float, id: Int, inside: Boolean) { if (inside && !mv) press(ui) }
                    override fun hints(ui: Ui) = "A  suggestions for this chord    R-stick or A + L/R  change" })
                add(Field("count", 20f, 842f, 210f, 62f, "Chords", { "${s.p.chords.size}" }) { d -> val k = listOf(2, 4, 8); val m = k[(k.indexOf(s.p.chords.size).let { if (it < 0) 1 else it } + d.roundToInt().coerceIn(-1, 1)).coerceIn(0, 2)]; if (m != s.p.chords.size) { s.mark(); s.p.chords = List(m) { s.p.chords[it % s.p.chords.size] }; make(); ui.relayout() } }) }
            1 -> { pct("dens", 20f, row, 300f, "Busy", { dens }) { dens = it }; pct("leap", 328f, row, 300f, "Leaps", { leap }) { leap = it }; pct("rep", 636f, row, 300f, "Repeat", { rep }) { rep = it }; num("moct", 944f, row, 316f, "Octave", { "$moct" }) { moct = (moct + it).coerceIn(2, 7) } }
            2 -> { pick("bstyle", 20f, row, 400f, "Style", Theory.BASSES, { bstyle }) { bstyle = it }; num("boct", 428f, row, 300f, "Octave", { "$boct" }) { boct = (boct + it).coerceIn(0, 4) } }
            else -> { pick("groove", 20f, row, 400f, "Style", Theory.GROOVES, { groove }) { groove = it }; pct("busy", 428f, row, 300f, "Busy", { busy }) { busy = it } }
        }
        if (tab > 0) num("bars", 20f, 842f, 210f, "Bars", { "$bars" }) { val k = listOf(1, 2, 4, 8); bars = k[(k.indexOf(bars).let { q -> if (q < 0) 2 else q } + it.coerceIn(-1, 1)).coerceIn(0, 3)] }
        add(Button("new", 240f, 842f, 260f, 62f, { "New idea" }, { true }, Ink.YELLOW, 25f) { roll() }); add(Button("hear", 510f, 842f, 250f, 62f, { if (hear) "Stop listening" else "Listen" }, { hear }, Ink.GREEN, 25f) { listen(!hear) }); add(Button("write", 770f, 842f, 490f, 62f, { "Write to ${s.t.name}, scene ${s.slot[s.track] + 1}" }, { fits() }, Ink.ORANGE, 24f) { write() })
    }
    override fun back() {
        g.panel(8f, 264f, 1264f, 648f); val y = if (tab == 0) 520f else 352f; val h = 828 - y; dark(20f, y, 1240f, h); val n = made; val left = if (tab == 3) 140f else 24f; val w = (1256 - left) / (bars * BAR)
        for (b in 0 until bars * 4) g.line(left + b * PPQ * w, y + 2, left + b * PPQ * w, y + h - 2, if (b % 4 == 0) 0xFF484848.toInt() else 0xFF242424.toInt(), if (b % 4 == 0) 2f else 1f)
        if (n.isNotEmpty()) { val lo = if (tab == 3) 0 else n.minOf { it.pitch } - 1; val hi = if (tab == 3) 15 else max(lo + 14, n.maxOf { it.pitch } + 1); val rh = (h - 16) / (hi - lo + 1); for (x in n) { val px = left + x.start * w; val py = if (tab == 3) y + 8 + x.pitch * rh else y + 8 + (hi - x.pitch) * rh; g.box(px + 1, py, max(5f, x.len * w - 2), max(3f, rh - 2), Ink.mix(Ink.BG, ui.color(s.track), .4f + .6f * x.vel / 127), 2f); if (tab == 1 && rh > 15 && x.len * w > 44) g.text(Theory.name(x.pitch), px + 6, py + rh / 2, min(18f, rh), Ink.DARK, -1, true) }; if (tab == 3) for (q in n.map { it.pitch }.distinct()) g.text(Params.MODELS[s.t.v[P.drum(q, 0)].roundToInt().coerceIn(0, 17)], 30f, y + 8 + (q + .5f) * rh, 17f, Ink.DIM) }
        if (hear && s.live.playing) { val px = left + s.live.clipPos(s.track) * w; g.line(px, y + 2, px, y + h - 2, Color.WHITE, 2.5f) }; if (!fits()) g.text(if (tab == 3) "Grooves need a drum track" else "Notes need a synth track", 640f, y + 24, 20f, Ink.YELLOW, 0)
    }
    private var heardOn = -1
    override fun over() { if (hear && heardOn != s.track * 100 + s.slot[s.track]) { if (heardOn >= 0) { hear = false; heardOn = -1 } else heardOn = s.track * 100 + s.slot[s.track] } else if (!hear) heardOn = -1 }
    override fun enter() { if (s.t.drum && tab != 3) tab = 3 else if (!s.t.drum && tab == 3) tab = 0; make() }
    override fun leave() { if (hear) listen(false) }
}

/** Projects, export, buttons and options. */
class SetupPage(ui: Ui) : Page("SETUP", ui) {
    override val tracks = 0; private var tab = 0; private var wait = ""
    private fun keep(f: () -> Unit) { if (s.changed) ui.menu("The open project has unsaved changes", listOf("Save first", "Go on without saving", "Cancel")) { if (it == 0) { save(f) } else if (it == 1) f() } else f() }
    private fun save(then: () -> Unit = {}) { if (s.p.name == "Untitled" || !s.exists(s.p.name)) saveAs(then) else { s.saveAs(s.p.name); then() } }
    private fun saveAs(then: () -> Unit = {}) = ui.type("Name of the project", s.p.name) { n -> if (s.exists(n) && n != s.p.name) ui.ask("$n exists already. Replace it?", "Replace") { s.saveAs(n); then() } else { s.saveAs(n); then() } }
    private fun learn(key: String, f: (Int) -> Unit) { wait = key; s.say("Press the button for it now"); ui.input.capture = { c -> wait = ""; f(c); s.say("Now on ${Input.label(c)}"); ui.relayout() } }
    override fun build() {
        listOf("Project", "Buttons", "Options").forEachIndexed { i, n -> add(Button("tab$i", 8f + i * 250, 142f, 242f, 56f, { n }, { tab == i }) { tab = i; cancel(); ui.relayout() }) }
        when (tab) {
            0 -> { var i = 0; fun b(k: String, l: String, c: Int = Ink.ORANGE, f: () -> Unit) { add(Button(k, 24f + i % 2 * 300, 290f + i / 2 * 84, 288f, 72f, { l }, color = c, size = 24f, go = f)); i++ }
                b("save", "Save") { save() }; b("saveas", "Save as...") { saveAs() }; b("open", "Open...") { val l = s.projects(); if (l.isEmpty()) s.say("Nothing saved yet") else keep { ui.menu("Open", l, l.indexOf(s.p.name)) { s.load(l[it]) } } }; b("new", "New, empty") { keep { s.fresh(false) } }; b("demo", "Demo project") { keep { s.fresh(true) } }; b("del", "Delete...") { val l = s.projects(); if (l.isEmpty()) s.say("Nothing saved yet") else ui.menu("Delete which project?", l) { k -> ui.ask("Delete ${l[k]} for good?", "Delete") { s.delete(l[k]) } } }; b("fopen", "Open a file...") { keep { ui.onOpenFile() } }; b("fsave", "Save to a file...") { ui.onSaveFile() }
                add(Button("wav", 660f, 290f, 590f, 72f, { "Export WAV" }, size = 24f) { s.export(false) }); add(Button("stems", 660f, 374f, 590f, 72f, { "Export WAV + one file per track" }, size = 24f) { s.export(true) }); if (s.busy != null) add(Button("stopx", 660f, 458f, 590f, 72f, { "Cancel export" }, { true }, Ink.RED, 24f) { s.busy?.cancelled = true }) }
            1 -> { Act.entries.forEachIndexed { i, a -> add(key("nav${a.name}", 20f + i % 2 * 310, 256f + i / 2 * 70, 302f, 62f, a.label, { ui.input.navKey(a) }) { learn("nav${a.name}") { c -> ui.input.mapNav(a, c) } }) }
                for (i in 0 until Input.PLAY.size) { val l = if (i < 12) "Pad ${i + 1}" else if (i == 12) "Octave -" else "Octave +"; add(key("play$i", 652f + i % 2 * 310, 256f + i / 2 * 70, 302f, 62f, l, { ui.input.playKey(i) }) { learn("play$i") { c -> ui.input.mapPlay(i, c) } }) }
                add(Button("usual", 20f, 838f, 612f, 60f, { "Back to the usual buttons" }) { ui.ask("Put every button back?", "Put back") { ui.input.defaults() } }) }
            else -> { add(Button("count", 24f, 280f, 600f, 66f, { if (s.countIn) "Count-in before recording: on" else "Count-in before recording: off" }, { s.countIn }) { s.countIn = !s.countIn }); val q = listOf(0, STEP / 2, STEP, PPQ / 2); val n = listOf("as played", "1/32", "1/16", "1/8"); add(Field("rq", 24f, 356f, 600f, 66f, "Recorded notes snap to", { n[q.indexOf(s.recSnap).coerceAtLeast(0)] }) { s.recSnap = q[(q.indexOf(s.recSnap) + it.roundToInt()).coerceIn(0, 3)] }); add(Field("vel", 24f, 432f, 600f, 66f, "Velocity of buttons", { "${s.velocity}" }) { s.velocity = s.velocity + it.roundToInt() * 5 })
                add(Button("panic", 24f, 508f, 600f, 66f, { "All sound off" }, color = Ink.RED) { s.panic() }) }
        }
    }
    private fun key(k: String, x: Float, y: Float, w: Float, h: Float, label: String, code: () -> Int, go: () -> Unit) = object : Ctl(k, x, y, w, h) {
        override fun draw(g: Gfx, ui: Ui, focus: Boolean) { val on = wait == key; val lit = code() == ui.input.lastKey && System.currentTimeMillis() - seenAt < 400; g.box(x, y, w, h, if (on) Ink.GREEN else if (lit) Ink.LINE else Ink.RAISED); g.text(label, x + 14, cy, 21f, if (on) Ink.DARK else Ink.TEXT, -1, max = w - 120); g.text(if (on) "press..." else Input.label(code()), x + w - 14, cy, 22f, if (on) Ink.DARK else Ink.ORANGE, 1, true); ring(g, ui, focus) }
        override fun press(ui: Ui) = go(); override fun hints(ui: Ui) = "A, then press the button that should do this. Two jobs simply trade places" }
    private var seenKey = 0; private var seenAt = 0L
    private val version by lazy { ui.context.packageManager.getPackageInfo(ui.context.packageName, 0).versionName ?: "" }
    private fun cancel() { wait = ""; ui.input.capture = null }
    override fun leave() = cancel()
    override fun back() {
        if (ui.input.lastKey != seenKey) { seenKey = ui.input.lastKey; seenAt = System.currentTimeMillis() }
        when (tab) {
            0 -> { g.panel(8f, 210f, 630f, 424f); g.text(s.p.name + if (s.changed) "  (not saved)" else "", 28f, 250f, 28f, bold = true, max = 590f); g.panel(644f, 210f, 628f, 424f); g.text("Export", 664f, 250f, 28f, bold = true); g.text("24-bit, 48 kHz, to Music/SoundPad", 1252f, 250f, 20f, Ink.DIM, 1); g.panel(8f, 644f, 1264f, 266f); listOf("The open project is kept when you leave the app, saved or not.", "To move a project to or from SoundPad on Windows or Mac, use the file buttons. Samples come along.", "Export takes the song timeline. If it is empty, it takes the clips that are playing now.", "Files per track leave out the master effects, so they can be mixed again elsewhere.", "Your own samples: PADS or SOUND on a drum track, then Load sample.").forEachIndexed { i, t -> g.text(t, 32f, 682f + i * 44, 22f, Ink.DIM) } }
            1 -> { g.panel(8f, 208f, 630f, 704f); g.text("Moving around", 28f, 232f, 23f, bold = true); g.panel(642f, 208f, 630f, 704f); g.text("Play mode", 662f, 232f, 23f, bold = true); g.text("Last pressed:  ${if (seenKey == 0) "-" else Input.label(seenKey)}", 662f, 780f, 22f, Ink.DIM); g.text("Left stick moves, right stick turns the chosen knob.", 662f, 820f, 20f, Ink.DIM) }
            else -> { g.panel(8f, 210f, 632f, 700f, "Playing and recording"); g.panel(646f, 210f, 626f, 700f, "Engine"); listOf("Sound" to "48 kHz, stereo, 32-bit float inside", "Load" to "${(s.live.load * 100).roundToInt()}%", "Voices" to "${s.live.voices}", "Dropouts" to "${s.live.dropouts}", "Version" to version).forEachIndexed { i, (a, b) -> g.text(a, 670f, 290f + i * 46, 22f, Ink.DIM); g.text(b, 1250f, 290f + i * 46, 22f, Ink.TEXT, 1, true) } }
        }
    }
}
