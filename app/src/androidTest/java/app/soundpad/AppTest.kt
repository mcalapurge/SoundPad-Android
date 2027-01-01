package app.soundpad

import android.net.Uri
import android.provider.MediaStore
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.*
import org.junit.Assert.*
import java.io.File
import kotlin.math.sin
import kotlin.random.Random

/** Uses the running app the way a player does: with buttons, sticks and fingers. */
class AppTest {
    private val ins = InstrumentationRegistry.getInstrumentation(); private lateinit var sc: ActivityScenario<MainActivity>; private lateinit var a: MainActivity
    private val s get() = a.studio; private val ui get() = a.ui
    @Before fun open() { val d = ins.targetContext.filesDir; File(d, "autosave.json").delete(); ins.targetContext.getSharedPreferences("soundpad", 0).edit().clear().commit(); sc = ActivityScenario.launch(MainActivity::class.java); sc.onActivity { a = it }; pause(300) }
    @After fun close() { sc.close() }
    private fun <T> main(f: () -> T): T { var r: Result<T>? = null; ins.runOnMainSync { r = runCatching(f) }; return r!!.getOrThrow() }
    private fun pause(ms: Long) = Thread.sleep(ms)
    private fun until(what: String, ms: Long = 5000, f: () -> Boolean) { val t = System.currentTimeMillis(); while (System.currentTimeMillis() - t < ms) { if (main(f)) return; pause(20) }; fail("Waited for: $what") }
    private fun down(k: Int) = main { a.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, k)) }; private fun up(k: Int) = main { a.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, k)) }
    private fun press(vararg k: Int) { for (x in k) { down(x); up(x) } }
    private fun stick(axis: Int, v: Float) = main { val p = MotionEvent.PointerProperties().apply { id = 0 }; val c = MotionEvent.PointerCoords().apply { setAxisValue(axis, v) }; val t = android.os.SystemClock.uptimeMillis(); a.dispatchGenericMotionEvent(MotionEvent.obtain(t, t, MotionEvent.ACTION_MOVE, 1, arrayOf(p), arrayOf(c), 0, 0, 1f, 1f, 1, 0, InputDevice.SOURCE_JOYSTICK, 0)) }
    private fun touch(type: Int, x: Float, y: Float) = main { val t = android.os.SystemClock.uptimeMillis(); val k = ui.width / 1280f; ui.onTouchEvent(MotionEvent.obtain(t, t, type, x * k, y * k, 0)) }
    private fun tap(x: Float, y: Float) { touch(MotionEvent.ACTION_DOWN, x, y); touch(MotionEvent.ACTION_UP, x, y) }
    private val A = KeyEvent.KEYCODE_BUTTON_A; private val B = KeyEvent.KEYCODE_BUTTON_B; private val X = KeyEvent.KEYCODE_BUTTON_X; private val Y = KeyEvent.KEYCODE_BUTTON_Y; private val UP = KeyEvent.KEYCODE_DPAD_UP; private val DN = KeyEvent.KEYCODE_DPAD_DOWN; private val LT = KeyEvent.KEYCODE_DPAD_LEFT; private val RT = KeyEvent.KEYCODE_DPAD_RIGHT; private val L1 = KeyEvent.KEYCODE_BUTTON_L1; private val R1 = KeyEvent.KEYCODE_BUTTON_R1; private val R2 = KeyEvent.KEYCODE_BUTTON_R2; private val START = KeyEvent.KEYCODE_BUTTON_START; private val SEL = KeyEvent.KEYCODE_BUTTON_SELECT; private val L3 = KeyEvent.KEYCODE_BUTTON_THUMBL

    @Test fun playsSoundAndStops() { press(START); until("playing") { s.live.playing && s.live.peak(MASTER, 0) > .05f }; pause(1500); val u = main { s.live.dropouts }; pause(2000); assertTrue("dropouts while playing", main { s.live.dropouts } - u <= 2); press(START); until("stopped") { !s.live.playing }; until("silence", 15000) { s.live.peak(MASTER, 0) < .01f } }

    @Test fun pianoRollWithButtons() {
        main { s.bus = 4; s.slot[4] = 6; ui.goto("NOTES") }; pause(100); press(A); assertEquals(1, main { s.clip!!.notes.size }); val n = main { s.clip!!.notes[0].copy() }; assertTrue(Theory.inScale(n.pitch, 9, Theory.SCALES[0]))
        down(A); press(RT); press(UP); up(A); val m = main { s.clip!!.notes[0].copy() }; assertEquals(n.start + STEP, m.start); assertTrue(m.pitch > n.pitch)
        down(Y); press(RT); up(Y); assertEquals(m.len + STEP, main { s.clip!!.notes[0].len }); val v = main { s.clip!!.notes[0].vel }; stick(MotionEvent.AXIS_Z, -1f); pause(300); stick(MotionEvent.AXIS_Z, 0f); assertTrue(main { s.clip!!.notes[0].vel } < v)
        press(X); assertEquals(0, main { s.clip!!.notes.size }); main { s.undo() }; assertEquals(1, main { s.clip!!.notes.size })
        down(Y); press(A); up(Y); assertTrue("suggested note added", main { s.clip!!.notes.size } >= 1)
    }
    @Test fun stepsWithTouchAndButtons() { main { s.bus = 0; s.slot[0] = 7; ui.goto("NOTES") }; pause(100); tap(230f, 296f); assertEquals(listOf(Note(0, 12, 0, 100)), main { s.clip!!.notes.toList() }); tap(230f, 296f); assertEquals(0, main { s.clip!!.notes.size }); touch(MotionEvent.ACTION_DOWN, 230f, 362f); for (i in 1..3) touch(MotionEvent.ACTION_MOVE, 230f + 67 * i, 362f); touch(MotionEvent.ACTION_UP, 431f, 362f); assertEquals(4, main { s.clip!!.notes.count { it.pitch == 1 } }); press(DN, A); assertEquals(1, main { s.clip!!.notes.count { it.pitch == 2 } }) }
    @Test fun knobsTurnWithStickButtonsAndFinger() {
        main { s.bus = 6; ui.goto("SOUND"); ui.focus(ui.page.ctls.first { it.key == "p6.7" }) }; val id = P.LEVEL; val v0 = main { s.get(6, id) }; stick(MotionEvent.AXIS_RZ, 1f); pause(250); stick(MotionEvent.AXIS_RZ, 0f); val v1 = main { s.get(6, id) }; assertTrue("$v0 $v1", v1 < v0)
        down(A); press(RT, RT); up(A); val v2 = main { s.get(6, id) }; assertEquals(v1 + .04f, v2, .002f); val k = main { ui.page.ctls.first { it.key == "p6.7" } }; touch(MotionEvent.ACTION_DOWN, k.cx, k.cy); for (i in 1..8) touch(MotionEvent.ACTION_MOVE, k.cx, k.cy + i * 10); touch(MotionEvent.ACTION_UP, k.cx, k.cy + 80); assertTrue(main { s.get(6, id) } < v2 - .1f); main { ui.focus(k) }; press(X); assertEquals(.8f, main { s.get(6, id) }, .001f)
    }
    @Test fun buttonsCanBeRemapped() { val t0 = main { ui.at }; main { ui.input.mapNav(Act.PAGE_R, KeyEvent.KEYCODE_BUTTON_X) }; assertEquals("the old job moved over", R1, main { ui.input.navKey(Act.ALT) }); press(X); assertEquals(t0 + 1, main { ui.at }); press(R1); assertEquals(t0 + 1, main { ui.at }); assertEquals(KeyEvent.KEYCODE_BUTTON_X, Input(main { s.prefs }).navKey(Act.PAGE_R)); main { ui.goto("SETUP"); ui.input.defaults(); ui.focus(ui.page.ctls.first { it.key == "tab1" }) }; press(A); main { ui.focus(ui.page.ctls.first { it.key == "navOK" }) }; press(A, B); assertEquals(B, main { ui.input.navKey(Act.OK) }); assertEquals(A, main { ui.input.navKey(Act.BACK) }) }
    @Test fun playModeRecordsNotesAndKnobs() {
        main { s.bus = 4; s.slot[4] = 6; s.countIn = false; for (i in 0 until TRACKS) s.launch(i, -1); s.launch(4, 6) }; press(L3); until("recording") { s.rec && s.live.playing && s.live.slot(4) == 6 }; press(SEL); assertTrue(main { ui.playMode }); down(LT); pause(200); up(LT); pause(150); down(A); pause(200); up(A); until("two notes") { s.clip!!.notes.size == 2 }; assertTrue(main { s.clip!!.notes.all { it.start % STEP == 0 } })
        for (i in 0..20) { main { s.set(4, P.CUT, .3f + i * .02f) }; pause(40) }; assertTrue("automation recorded", main { s.clip!!.lanes[P.CUT]?.count { !it.isNaN() } ?: 0 } >= 4); press(SEL); press(START); until("stopped") { !s.live.playing && !s.rec }; main { s.launch(4, 6); s.play() }; until("automation plays") { s.bus == 4 && s.live.auto[P.CUT] && kotlin.math.abs(s.live.values[P.CUT] - s.get(4, P.CUT)) > .02f }
    }
    @Test fun sampleImportPlaysAndIsKept() { val f = File(ins.targetContext.cacheDir, "My Snap!.wav"); val w = FloatArray(12000) { sin(it * .06f) * .7f }; Wav.write(f, Pcm(w, w, 44100)); main { s.bus = 0; s.import(Uri.fromFile(f), 5) }; until("sample loaded") { s.t.samples[5] != null }; assertEquals(Params.SAMPLE, main { s.t.v[P.drum(5, 0)].toInt() }); pause(800); main { s.padDown(1, 5, 1f) }; until("sample heard", 1000) { s.live.peak(0, 0) > .1f }; main { s.padUp(1); s.saveAs("Test one"); s.fresh(false) }; assertNull(main { s.p.tracks[0].samples[5] }); main { s.load("Test one") }; assertEquals("My Snap.wav", main { s.p.tracks[0].samples[5] }); main { s.delete("Test one") } }
    @Test fun projectsGoThroughAFile() {
        val f = File(ins.targetContext.cacheDir, "x.soundpad"); val w = FloatArray(12000) { sin(it * .06f) * .7f }; Wav.write(File(s.samples.dir, "Bundle Test.wav"), Pcm(w, w, 44100)); main { s.bus = 0; s.setSample(4, "Bundle Test.wav"); s.setBpm(91f); s.saveBundle(Uri.fromFile(f)) }; until("saved") { s.message.startsWith("Saved to a file") }
        File(s.samples.dir, "Bundle Test.wav").delete(); main { s.fresh(false); s.openBundle(Uri.fromFile(f)) }; until("opened") { s.p.bpm == 91f }; assertEquals("Bundle Test.wav", main { s.p.tracks[0].samples[4] }); assertTrue(File(s.samples.dir, "Bundle Test.wav").exists()); assertTrue(main { s.changed }); File(s.samples.dir, "Bundle Test.wav").delete(); f.delete()
        main { ui.goto("SETUP") }; pause(100); assertNotNull(main { ui.page.ctls.find { it.key == "fsave" } })
    }
    @Test fun openingAFileNeverDiscardsNewerEdits() {
        val f = File(ins.targetContext.cacheDir, "y.soundpad"); main { s.setBpm(91f); s.saveBundle(Uri.fromFile(f)) }; until("saved") { s.message.startsWith("Saved to a file") }
        main { s.openBundle(Uri.fromFile(f)); s.setBpm(133f) }; until("refused") { s.message.startsWith("Not opened") }; assertEquals(133f, main { s.p.bpm }, 0f)
        for (change in listOf<() -> Unit>({ s.setSong(!s.p.songMode) }, { s.setQuant(if (s.p.quant == 0) 1 else 0) }, { s.saveAs("Renamed") }, { s.t.octave++ }, { s.t.chords = !s.t.chords })) { main { s.hush(); s.openBundle(Uri.fromFile(f)); change() }; until("refused") { s.message.startsWith("Not opened") } }
        main { s.delete("Renamed") }
        // an older request that fails later says nothing
        main { s.openBundle(Uri.fromFile(File(f.path + ".none"))); s.openBundle(Uri.fromFile(f)) }; until("opened") { s.message.startsWith("Opened") }; pause(300); assertTrue(main { s.message }.startsWith("Opened")); assertEquals(91f, main { s.p.bpm }, 0f)
        main { s.setSample(3, "Nowhere.wav"); s.saveBundle(Uri.fromFile(f)) }; until("missing") { s.message.contains("Nowhere is missing") }; assertTrue(f.length() > 0); f.delete()
    }
    @Test fun songPlaysTheTimeline() { main { s.setSong(true) }; press(START); until("drums from the timeline") { s.live.playing && s.live.peak(0, 0) > .05f }; main { s.seek(16) }; until("lead at bar 17", 4000) { s.live.pos >= 16 * BAR && s.live.peak(4, 0) > .02f }; press(START) }
    @Test fun exportWritesAudio() {
        main { s.editSong { for (t in s.p.tracks) { t.blocks.removeAll { it.bar > 3 } } }; s.p.name = "Export test"; s.export(true) }; until("export", 90000) { s.busy == null }; assertTrue(main { s.message }, main { s.message }.startsWith("Saved 3 files")); val cr = ins.targetContext.contentResolver; val u = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        cr.query(u, arrayOf("_id", "_display_name"), "_display_name LIKE 'Export test%'", null, null)!!.use { c -> assertEquals(3, c.count); while (c.moveToNext()) { val q = Uri.withAppendedPath(u, c.getLong(0).toString()); val b = cr.openInputStream(q)!!.use { it.readBytes() }; val secs = (b.size - 44) / 6 / 48000.0; assertEquals(4 * 4 * 60 / 126.0 + 4, secs, .1); var pk = 0; for (i in 44 until b.size - 2 step 3) pk = maxOf(pk, kotlin.math.abs((b[i + 2].toInt() shl 8) or (b[i + 1].toInt() and 255))); assertTrue("${c.getString(1)} peak $pk", pk in 2000..32767); cr.delete(q, null, null) } } }
    @Test fun ideasGoIntoAClip() { main { s.bus = 5; s.slot[5] = 9; ui.goto("IDEAS"); ui.focus(ui.page.ctls.first { it.key == "tab1" }) }; press(A); for (k in listOf("new", "hear")) { main { ui.focus(ui.page.ctls.first { it.key == k }) }; press(A) }; assertTrue(main { s.previewing }); assertNull(main { s.clip }); main { ui.focus(ui.page.ctls.first { it.key == "write" }) }; press(A); assertTrue(main { s.clip!!.notes.size } > 3) }
    @Test fun leavingAndReturningKeepsTheProject() { main { s.bus = 2; s.set(2, P.CUT, .123f); s.setBpm(99f) }; sc.recreate(); sc.onActivity { a = it }; pause(300); assertEquals(99f, main { s.p.bpm }, 0f); assertEquals(.123f, main { s.get(2, P.CUT) }, .001f) }
    /** Thousands of random presses, sticks and touches on every page must never crash or spoil the project. */
    @Test fun monkey() {
        val t0 = System.currentTimeMillis() / 1000
        val r = Random(7); val keys = listOf(A, A, A, B, X, Y, UP, UP, DN, DN, LT, LT, RT, RT, L1, R1, R1, R2, KeyEvent.KEYCODE_BUTTON_L2, START, SEL, L3, KeyEvent.KEYCODE_BUTTON_THUMBR); val held = HashSet<Int>()
        for (i in 0 until 6000) { when (r.nextInt(12)) { 0 -> { val x = r.nextFloat() * 1280; val y = 131 + r.nextFloat() * 780; main { if (!ui.hasWindowFocus()) Unit }; touch(MotionEvent.ACTION_DOWN, x, y); repeat(3) { touch(MotionEvent.ACTION_MOVE, x + r.nextInt(-150, 150), y + r.nextInt(-150, 150)) }; touch(MotionEvent.ACTION_UP, x, y) } 1 -> stick(MotionEvent.AXIS_Z, r.nextFloat() * 2 - 1); 2 -> stick(MotionEvent.AXIS_Z, 0f); else -> { val k = keys[r.nextInt(keys.size)]; if (k in held) { held.remove(k); up(k) } else if (r.nextInt(4) == 0) { held.add(k); down(k) } else press(k) } }; if (i % 200 == 0) { main { val t = s.p.json(); assertEquals(t, Project.parse(t).json()); for (b in 0 until BUSES) for (v in s.p.v(b)) assertTrue(v.isFinite()); assertFalse(s.live.peak(MASTER, 0).isNaN()) } } }
        until("exports to end", 120000) { s.busy == null }
        // Random presses can export songs; remove only what this run wrote.
        ins.targetContext.contentResolver.delete(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, "date_added >= ? AND relative_path LIKE 'Music/SoundPad%'", arrayOf(t0.toString()))
    }
}
