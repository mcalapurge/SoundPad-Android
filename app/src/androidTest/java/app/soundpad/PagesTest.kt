package app.soundpad

import android.net.Uri
import android.view.KeyEvent
import android.view.MotionEvent
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** Everything the pages offer: each menu entry, field and question does what it says. */
class PagesTest : Player() {
    private val notes get() = main { s.clip?.notes?.map { it.copy() } ?: emptyList() }
    private fun tool(what: String) { tapOn("tools"); pick(what) }
    /** An empty project with four notes on a synth track, on the Notes page. */
    private fun tune() { main { s.fresh(false); s.bus = 4; s.slot[4] = 0; s.putClip(4, 0, Clip(BAR * 2, ArrayList(listOf(69, 72, 76, 81).mapIndexed { i, p -> Note(i * PPQ + 5, STEP, p, 90) }))); ui.goto("NOTES"); ui.relayout() }; pause(100) }

    @Test fun everyPageShowsEveryTrack() { for (p in listOf("CLIPS", "SONG", "NOTES", "PADS", "SOUND", "FX", "MIXER", "TAPE", "IDEAS", "SETUP")) for (t in listOf(0, 4)) { main { s.bus = t; ui.goto(p); ui.relayout() }; pause(60); assertEquals(p, main { ui.page.name }); assertTrue(main { ui.page.ctls.isNotEmpty() }) } }

    // ---- notes ----
    @Test fun toolsChangeTheNotes() {
        tune(); tool("Quantise"); assertEquals(listOf(0, PPQ, PPQ * 2, PPQ * 3), notes.map { it.start }); tool("Octave up"); assertEquals(listOf(81, 84, 88, 93), notes.map { it.pitch }); tool("Octave down"); tool("Scale step up"); assertEquals(listOf(71, 74, 77, 83), notes.map { it.pitch }); tool("Scale step down"); assertEquals(listOf(69, 72, 76, 81), notes.map { it.pitch })
        tool("Legato"); assertEquals(listOf(PPQ, PPQ, PPQ, BAR * 2 - PPQ * 3), notes.map { it.len }); tool("Reverse"); assertEquals(listOf(BAR * 2 - PPQ, BAR * 2 - PPQ * 2, BAR * 2 - PPQ * 3, 0), notes.map { it.start })
        tool("Half speed"); assertEquals(BAR * 4, main { s.clip!!.len }); tool("Double speed"); assertEquals(BAR * 2, main { s.clip!!.len }); assertEquals(BAR * 2 - PPQ, notes[0].start); tool("Double length"); assertEquals(8, notes.size); tool("Humanise"); assertTrue(notes.all { it.vel in 1..127 && it.start in 0 until BAR * 4 })
        main { s.clip!!.lane(P.CUT)[0] = .5f }; tool("Clear automation"); assertTrue(main { s.clip!!.lanes.isEmpty() }); tool("Clear notes"); assertTrue(notes.isEmpty()); main { s.undo() }; assertEquals(8, notes.size)
    }
    @Test fun clipsStayBetweenOneAndSixteenBars() { tune(); for (w in listOf("Double length", "Half speed")) { repeat(6) { tool(w) }; assertEquals(w, BAR * 16, main { s.clip!!.len }) }; repeat(7) { tool("Double speed") }; assertEquals(BAR, main { s.clip!!.len }); assertTrue(notes.all { it.start < BAR && it.len > 0 }) }
    @Test fun suggestionsStayInTheScale() { tune(); repeat(5) { tool("Add suggested note") }; assertTrue(notes.all { Theory.inScale(it.pitch, s.p.root, s.p.sc) }); tapOn("suggest"); tapOn("suggest") }
    @Test fun aFingerCanErase() { tune(); tool("Erase with touch"); val n = notes.size; for (r in 0 until 16) { val y = 290f + r * 32; touch(MotionEvent.ACTION_DOWN, 95f, y); for (x in 1..40) touch(MotionEvent.ACTION_MOVE, 95f + x * 28, y); touch(MotionEvent.ACTION_UP, 1215f, y) }; assertTrue(notes.size < n); tool("Draw with touch") }
    @Test fun fieldsOfTheNotesPage() {
        tune(); tapOn("clip"); pick("Scene 3"); assertEquals(2, main { s.slot[4] }); tool("Quantise"); tapOn("clip"); pick("Scene 1"); tapOn("snap"); pick("1/4"); tool("Quantise"); assertTrue(notes.all { it.start % PPQ == 0 })
        tapOn("stamp"); pick("Triad"); tapOn("lane"); val cut = main { Params.title(4, P.CUT, s.t.v) }; pick(cut); touch(MotionEvent.ACTION_DOWN, 120f, 820f); for (i in 1..20) touch(MotionEvent.ACTION_MOVE, 120f + i * 50, 820f + i * 3); touch(MotionEvent.ACTION_UP, 1120f, 880f); assertTrue(main { s.clip!!.lanes[P.CUT]!!.count { !it.isNaN() } } > 5)
        for (k in listOf("len", "zoom", "snap", "stamp", "lane", "clip")) for (v in listOf(1f, -1f)) turn(k, v); assertTrue(main { s.clip?.len ?: BAR } in BAR..BAR * 16)
    }
    @Test fun rowsOfStepsAreFilled() {
        main { s.fresh(false); s.bus = 0; ui.goto("NOTES") }; for ((w, n) in listOf("Every beat" to 4, "Every 1/8" to 8, "Every 1/16" to 16, "Off-beats" to 4, "Beats 2 and 4" to 2, "Clear row" to 0)) { tapOn("fill"); pick(w); assertEquals(w, n, notes.size) }
        turn("len", 1f); turn("page", 1f); val v = main { s.velocity }; turn("vel", -1f); assertTrue(main { s.velocity } < v); for (w in listOf("Add suggested note", "Octave up", "Reverse", "Legato", "Humanise")) tool(w); tapOn("erase"); assertEquals("IDEAS", main { ui.page.name })
    }

    // ---- clips ----
    @Test fun theMenuOfAClip() {
        tune(); main { ui.goto("CLIPS") }; fun menu(k: Int, w: String) { main { ui.focus(ctl("c4.$k")) }; press(Y); pick(w) }; fun clip(k: Int) = main { s.p.tracks[4].clips[k] }
        menu(0, "Copy"); menu(2, "Paste"); assertEquals(4, clip(2)!!.notes.size); menu(0, "Duplicate below"); assertNotNull(clip(1)); menu(1, "Double length"); assertEquals(BAR * 4, clip(1)!!.len); menu(0, "Paste over"); menu(1, "Delete"); assertNull(clip(1)); menu(1, "New clip"); assertNotNull(clip(1)); assertEquals("NOTES", main { ui.page.name }); main { ui.goto("CLIPS") }; menu(0, "Edit notes"); assertEquals("NOTES", main { ui.page.name })
    }
    @Test fun buttonsBelowTheClips() {
        tune(); main { ui.goto("CLIPS") }; tapOn("paste"); assertEquals("Copy a clip first", main { s.message }); tapOn("copy"); for (k in 1 until SCENES) { tapOn("dup"); assertEquals(k, main { s.slot[4] }) }; tapOn("dup"); assertEquals("No empty place below", main { s.message }); tapOn("del"); assertNull(main { s.clip }); tapOn("del"); tapOn("dup"); tapOn("copy"); assertEquals("This place is empty", main { s.message }); tapOn("song"); assertTrue(main { s.message }.endsWith("is empty"))
        main { s.slot[4] = 0 }; tapOn("dbl"); tapOn("song"); assertEquals(4, main { s.p.songBars }); tapOn("song"); assertEquals(8, main { s.p.songBars }); if (main { ui.page.ctls.none { it.key == "s9" } }) tapOn("more"); tapOn("s9"); until("scene 10 plays") { s.live.playing && s.live.slot(4) == 9 }; tapOn("x4"); until("track stops") { s.live.slot(4) < 0 }; tapOn("stopall")
        tapOn("t4"); write("Lead"); assertEquals("Lead", main { s.p.tracks[4].name }); tapOn("t2"); assertEquals(2, main { s.track }); for (k in listOf("len", "quant")) turn(k, 1f); tapOn("col")
    }
    @Test fun theTimelineFromMenus() {
        tune(); main { ui.goto("SONG") }; tapOn("scene"); pick("Scene 1"); val n = main { s.p.songBars }; assertTrue(n >= 4); tapOn("loop"); assertTrue(main { s.p.loop }); for (k in listOf("la", "lb", "zoom")) turn(k, 1f); assertTrue(main { s.p.loopB > s.p.loopA }); tapOn("here"); tapOn("clear"); pick("Cancel"); assertEquals(n, main { s.p.songBars }); tapOn("clear"); pick("Clear"); assertEquals(0, main { s.p.songBars })
    }

    // ---- sound ----
    @Test fun everyTabOfTheSoundPage() {
        main { s.fresh(false); s.bus = 4; ui.goto("SOUND") }
        for (tab in 0..2) { tapOn("tab$tab"); for ((id, n) in listOf(P.A to Params.OSCS.size, P.F_TYPE to Params.FILTERS.size)) for (v in 0 until n) { main { s.set(4, id, v.toFloat()); ui.relayout() }; pause(20); assertEquals(v.toFloat(), main { s.get(4, id) }, 0f) }; for (k in main { ui.page.ctls.filter { it.turns }.map { it.key } }) { main { ctl(k).turn(ui, 1f) } } }
        tapOn("type"); pick("Drums"); assertTrue(main { s.t.drum }); tapOn("dp5"); assertEquals(5, main { s.pad }); main { s.set(4, P.drum(5, 1), .9f) }; tapOn("hear"); tapOn("rst"); assertEquals(Params.defaults(0)[P.drum(5, 1)], main { s.get(4, P.drum(5, 1)) }, 0f); tapOn("steps"); assertEquals("NOTES", main { ui.page.name }); main { ui.goto("SOUND") }; tapOn("type"); pick("Synth"); assertFalse(main { s.t.drum })
    }
    @Test fun samplesFromTheMenu() {
        main { s.fresh(false); s.bus = 0; s.pad = 2; ui.goto("PADS"); ui.onImport = { s.import(Uri.fromFile(sound("Menu Hit.wav")), it) } }; tapOn("smp"); pick("Import"); until("the sample") { s.t.samples[2] != null }; val n = main { s.t.samples[2]!! }
        main { s.pad = 3; ui.relayout() }; tapOn("smp"); pick(n.removeSuffix(".wav")); assertEquals(n, main { s.t.samples[3] }); tapOn("smp"); pick("Back to a drum sound"); assertNull(main { s.t.samples[3] }); val bad = File(ins.targetContext.cacheDir, "noise.wav").apply { writeText("this is no sound") }; main { s.import(Uri.fromFile(bad), 0) }; until("a message") { s.message.startsWith("Could not read") }; assertNull(main { s.t.samples[0] }); File(s.samples.dir, n).delete(); bad.delete()
    }
    /** A damaged sample is skipped, and the screen does not read it again and again. */
    @Test fun aDamagedSampleIsReadOnce() {
        val f = File(s.samples.dir, "Broken.wav"); f.writeBytes(ByteArray(200)); val at = 1_000_000_000_000L; f.setLastModified(at); assertNull(s.samples.get("Broken.wav")); sound("ok.wav").copyTo(f, true); f.setLastModified(at); assertNull("not read a second time", s.samples.get("Broken.wav")); f.setLastModified(at + 5000); assertNotNull("but again once it is replaced", s.samples.get("Broken.wav")); f.delete(); assertNull(s.samples.get("Nowhere.wav"))
    }
    @Test fun thePadsPage() {
        main { s.fresh(false); s.bus = 4; ui.goto("PADS") }; tapOn("scale"); pick("Dorian"); assertEquals("Dorian", main { s.p.sc.name }); val l = main { s.p.lock }; tapOn("lock"); assertNotEquals(l, main { s.p.lock }); tapOn("chords"); assertTrue(main { s.t.chords }); for (k in listOf("root", "oct", "vel")) turn(k, 1f); tapOn("pre"); press(DN, A); assertTrue(main { s.t.preset }.isNotEmpty())
        press(SEL); val o = main { s.t.octave }; press(main { ui.input.playKey(12) }); assertEquals(o - 1, main { s.t.octave }); press(main { ui.input.playKey(13) }); assertEquals(o, main { s.t.octave }); press(SEL); main { s.bus = 0; ui.relayout() }; tapOn("kit"); press(DN, A); assertTrue(main { s.t.preset }.isNotEmpty())
    }

    // ---- effects, mixer, tape ----
    private fun moves(b: Int, id: Int, key: String = "p$b.$id") { val v = main { s.get(b, id) }; turn(key, if (v > .5f) -1f else 1f); assertNotEquals("value $id of $b", v, main { s.get(b, id) }) }
    private fun flips(key: String, b: Int, id: Int) { val v = main { s.get(b, id) }; tapOn(key); assertEquals("$key", 1 - v, main { s.get(b, id) }, 0f); tapOn(key); assertEquals(v, main { s.get(b, id) }, 0f) }
    @Test fun effectsAreChosenMovedAndSwitchedOff() {
        tune(); main { ui.goto("FX"); for (k in 0 until SLOTS) s.set(4, P.fx(k, 0), 0f); ui.relayout() }; fun kind(k: Int) = main { Params.FX[s.get(4, P.fx(k, 0)).toInt()] }
        tapOn("fx0"); pick("Delay"); main { ui.relayout() }; assertEquals("Delay", kind(0)); flips("on0", 4, P.fx(0, 1)); val id = P.fx(0, 4); moves(4, id, "f0.2"); val v = main { s.get(4, id) }
        main { s.clip!!.lane(id)[0] = .25f }; tapOn("dn0"); main { ui.relayout() }; assertEquals(listOf("Empty", "Delay"), listOf(kind(0), kind(1))); assertEquals(v, main { s.get(4, id + 10) }, 0f); assertEquals("the recorded movement goes along", .25f, main { s.clip!!.lanes[id + 10]!![0] }, 0f); tapOn("up1"); main { ui.relayout() }; assertEquals("Delay", kind(0)); tapOn("up0"); assertEquals("Delay", kind(0)); main { ui.focus(ctl("fx0")) }; press(X); assertEquals("Empty", kind(0))
    }
    @Test fun everyControlOfTheMixer() {
        main { ui.goto("MIXER") }; for (b in 0 until BUSES) { moves(b, P.VOL, "vol$b"); if (b == MASTER) moves(b, P.LIM_GAIN) else { moves(b, P.PAN); flips("m$b", b, P.MUTE) }; if (b < TRACKS) { moves(b, P.SEND_A); moves(b, P.SEND_B); flips("s$b", b, P.SOLO) } }
        main { s.bus = 0 }; tapOn("n3"); assertEquals(3, main { s.bus }); tapOn("n3"); assertEquals("FX", main { ui.page.name })
    }
    @Test fun muteAndSoloAreHeard() { main { ui.goto("MIXER") }; press(KeyEvent.KEYCODE_BUTTON_START); until("drums") { s.live.peak(0, 0) > .05f }; tapOn("m0"); until("muted") { s.live.peak(0, 0) < .001f }; tapOn("m0"); until("back") { s.live.peak(0, 0) > .05f }; tapOn("s1"); until("another one alone") { s.live.peak(0, 0) < .001f }; main { s.stop() } }
    @Test fun theTapeMachine() {
        main { ui.goto("TAPE") }; flips("on", MASTER, P.T_ON); val seen = HashSet<List<Float>>(); for (i in 0..4) { tapOn("m$i"); assertEquals(1f, main { s.get(MASTER, P.T_ON) }, 0f); assertTrue("machine $i is like another one", seen.add(main { (P.T_DRIVE..P.T_MIX).map { s.get(MASTER, it) } })) }
        for (id in listOf(P.T_DRIVE, P.T_BIAS, P.T_WOW, P.T_FLUTTER, P.T_HISS, P.T_AGE, P.T_MIX, P.LIM_GAIN, P.T_STOP)) moves(MASTER, id); main { s.set(MASTER, P.T_HISS, 0f) }; press(KeyEvent.KEYCODE_BUTTON_START); until("sound") { s.live.peak(MASTER, 0) > .05f }; tapOn("stop"); until("the reels stand", 10000) { s.live.peak(MASTER, 0) < .01f }; tapOn("stop"); until("they run again") { s.live.peak(MASTER, 0) > .05f }; main { s.stop() }
    }
    /** What one button lets go, another one still holds. */
    @Test fun twoButtonsAtOnce() {
        val got = ArrayList<String>(); val t = object : Input.Target { override val playMode = false; override fun act(a: Act, down: Boolean, repeat: Boolean) { got.add("$a ${if (repeat) "again" else if (down) "down" else "up"}") }; override fun pad(i: Int, down: Boolean) {} }
        main { val i = Input(s.prefs); i.target = t; fun k(c: Int, down: Boolean) = i.key(KeyEvent(if (down) KeyEvent.ACTION_DOWN else KeyEvent.ACTION_UP, c))
            k(DN, true); k(RT, true); k(RT, false); got.clear(); i.frame(System.currentTimeMillis() + 1000); assertEquals(listOf("DOWN again"), got); k(DN, false); got.clear(); i.frame(System.currentTimeMillis() + 5000); assertTrue(got.isEmpty())
            k(Y, true); k(KeyEvent.KEYCODE_SHIFT_LEFT, true); got.clear(); k(Y, false); assertTrue("$got", got.isEmpty()); k(KeyEvent.KEYCODE_SHIFT_LEFT, false); assertEquals(listOf("FINE up"), got) }
    }

    // ---- setup ----
    @Test fun projectsAreSavedReplacedOpenedAndDeleted() {
        main { for (n in s.projects()) s.delete(n); ui.goto("SETUP"); s.changed = false }; for (k in listOf("open", "del")) { tapOn(k); assertEquals("Nothing saved yet", main { s.message }) }
        main { s.setBpm(90f) }; tapOn("save"); write("One"); assertTrue(main { s.exists("One") }); main { s.setBpm(91f) }; tapOn("save"); assertFalse(main { s.changed }); main { s.setBpm(150f) }; tapOn("saveas"); write("Two"); tapOn("saveas"); write("One"); pick("Cancel"); assertEquals("Two", main { s.p.name })
        tapOn("open"); pick("One"); assertEquals("not replaced", 91f, main { s.p.bpm }, 0f); tapOn("open"); pick("Two"); tapOn("saveas"); write("One"); pick("Replace"); assertEquals(150f, main { s.p.bpm }, 0f); main { s.setBpm(151f) }; tapOn("new"); pick("Save first"); assertEquals("Untitled", main { s.p.name }); tapOn("open"); pick("One"); assertEquals(151f, main { s.p.bpm }, 0f)
        for ((sure, left) in listOf("Cancel" to true, "Delete" to false)) { tapOn("del"); pick("Two"); pick(sure); assertEquals(left, main { s.exists("Two") }) }; main { s.setBpm(70f) }; tapOn("demo"); pick("Cancel"); assertEquals(70f, main { s.p.bpm }, 0f); tapOn("demo"); pick("Go on"); assertNotEquals(70f, main { s.p.bpm }); main { s.load("Nothing of this name") }; assertTrue(main { s.message }.contains("could not be opened")); main { s.delete("One") }
    }
    @Test fun optionsAndButtons() {
        main { ui.goto("SETUP") }; tapOn("tab2"); val c = main { s.countIn }; tapOn("count"); assertNotEquals(c, main { s.countIn }); turn("rq", -1f); turn("rq", -1f); assertEquals(0, main { s.recSnap }); tapOn("panic"); tapOn("tab1"); tapOn("play3"); press(Y); assertEquals(Y, main { ui.input.playKey(3) }); tapOn("usual"); pick("Put back"); assertNotEquals(Y, main { ui.input.playKey(3) })
        main { s.changed = false }; var asked = 0; main { ui.onOpenFile = { asked++ }; ui.onSaveFile = { asked++ } }; val t = main { ctl("tab0") }; tap(t.cx, t.cy); tapOn("fopen"); tapOn("fsave"); assertEquals(2, asked)
    }
    @Test fun anExportCanBeCancelled() { tune(); main { s.editSong { s.p.tracks[4].blocks.add(Block(0, 250, 0)) }; s.setBpm(40f); ui.goto("SETUP") }; tapOn("stems"); main { s.export(false); ui.relayout() }; tapOn("stopx"); until("cancelled", 20000) { s.busy == null }; assertEquals("Export cancelled", main { s.message }) }

    // ---- the bar on top ----
    @Test fun theBarOnTop() {
        fun at(x: Float) { tap(x, 34f) }
        at(486f); assertTrue(main { s.metro }); at(50f); until("plays") { s.live.playing }; at(486f); assertFalse(main { s.metro }); at(578f); assertTrue(main { s.p.songMode }); at(50f); until("stops") { !s.live.playing }; at(1100f); assertTrue(main { ui.playMode }); at(1100f)
        val b = main { s.p.bpm }; main { s.mark(); s.setBpm(b + 9) }; at(890f); assertEquals(b, main { s.p.bpm }, 0f); at(980f); assertEquals(b + 9, main { s.p.bpm }, 0f); main { s.countIn = false }; at(130f); until("records") { s.rec }; at(130f); main { s.stop() }
    }
    @Test fun aKeyboardWorksToo() { main { ui.goto("CLIPS") }; press(KeyEvent.KEYCODE_E); assertEquals("SONG", main { ui.page.name }); press(KeyEvent.KEYCODE_Q); assertEquals("CLIPS", main { ui.page.name }); press(KeyEvent.KEYCODE_ENTER) }
}
