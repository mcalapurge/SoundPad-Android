package app.soundpad

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.os.Handler
import android.os.Looper
import java.io.File
import kotlin.concurrent.thread
import kotlin.math.roundToInt

/** The open project together with its engine. Every change goes through here, so sound, undo and saving stay in step. */
class Studio(private val ctx: Context) {
    val prefs: SharedPreferences = ctx.getSharedPreferences("soundpad", Context.MODE_PRIVATE); val samples = Samples(ctx); private val dir = File(ctx.filesDir, "projects").apply { mkdirs() }; private val auto = File(ctx.filesDir, "autosave.json"); private val ui = Handler(Looper.getMainLooper())
    var p = Project(); private set; private val h = Native.create(); val live = Live()
    /** Selected bus (track, master or return), and the selected clip of each track. */
    var bus = 0; set(v) { field = v.coerceIn(0, BUSES - 1); if (field < TRACKS) track = field; Native.scopeOf(h, field) }
    var track = 0; private set; val slot = IntArray(TRACKS); var pad = 0
    val t get() = p.tracks[track]; val clip get() = t.clips[slot[track]]
    var rec = false; private set; var metro = prefs.getBoolean("metro", false); private set
    var message = ""; private set; private var messageAt = 0L; var changed = false; internal set; var busy: Export? = null; private set
    var velocity get() = prefs.getInt("velocity", 100); set(v) { prefs.edit().putInt("velocity", v.coerceIn(1, 127)).apply() }
    var countIn get() = prefs.getBoolean("countIn", true); set(v) { prefs.edit().putBoolean("countIn", v).apply() }
    /** Recorded notes snap to this many ticks; 0 keeps them as played. */
    var recSnap get() = prefs.getInt("recSnap", STEP); set(v) { prefs.edit().putInt("recSnap", v).apply() }
    /** Increases whenever something other than a value changed, so pages know to lay themselves out again. */
    var version = 0; private set

    fun say(s: String) { message = s; messageAt = System.currentTimeMillis() }
    fun hush() { message = "" }
    val showing get() = message.isNotEmpty() && System.currentTimeMillis() - messageAt < 2600

    // ---- start and stop ----
    fun begin() {
        val p0 = try { if (auto.exists()) Project.parse(auto.readText()) else null } catch (_: Exception) { auto.renameTo(File(ctx.filesDir, "autosave-damaged.json")); null }
        open(p0 ?: Demo.make()); if (p0 == null) firstScene()
    }
    private fun firstScene() { for (i in 0 until TRACKS) if (p.tracks[i].clips[0] != null) launch(i, 0) }
    fun resume() { if (!Native.start(h)) say("Audio could not start") }
    fun pause() { stop(); save(auto); Native.stop() }
    private fun save(f: File) { try { val tmp = File(f.path + ".tmp"); tmp.writeText(p.json()); if (!tmp.renameTo(f)) throw java.io.IOException("rename failed") } catch (e: Exception) { say("Could not save: ${e.message}") } }

    // ---- projects ----
    private fun open(q: Project) { Native.cmd(h, Native.STOP, 0, 0, 0f); Native.cmd(h, Native.PANIC, 0, 0, 0f); p = q; undo.clear(); redo.clear(); lastTag = ""; for (i in 0 until TRACKS) { Native.cmd(h, Native.LAUNCH, i, -1, 0f); slot[i] = q.tracks[i].clips.indexOfFirst { it != null }.coerceAtLeast(0) }; push(); bus = 0; rec = false; flags(); changed = false; version++ }
    private fun push() = Loader.all(h, p, samples, true)
    private fun flags() = Native.flags(h, p.bpm, p.swing, p.songMode, metro, rec, p.quant)
    fun projects(): List<String> = dir.listFiles()?.filter { it.name.endsWith(".json") }?.sortedByDescending { it.lastModified() }?.map { it.name.removeSuffix(".json") } ?: emptyList()
    private fun file(n: String) = File(dir, n.replace(Regex("[^A-Za-z0-9 _-]"), "").trim().take(40).ifEmpty { "Untitled" } + ".json")
    fun exists(n: String) = file(n).exists()
    fun saveAs(n: String) { val f = file(n); p.name = f.name.removeSuffix(".json"); save(f); changed = false; say("Saved ${p.name}"); version++ }
    fun load(n: String) { try { open(Project.parse(file(n).readText())); say("Opened $n") } catch (e: Exception) { say("$n could not be opened") } }
    fun delete(n: String) { file(n).delete(); say("Deleted $n"); version++ }
    fun fresh(demo: Boolean) { open(if (demo) Demo.make() else Demo.blank()); if (demo) firstScene() }

    // ---- undo ----
    private val undo = ArrayDeque<String>(); private val redo = ArrayDeque<String>(); private var lastTag = ""; private var lastAt = 0L
    /** Remembers the project before a change. Changes with the same [tag] in quick succession, like turning one knob, count as one. */
    fun mark(tag: String = "") { val now = System.currentTimeMillis(); val same = tag.isNotEmpty() && tag == lastTag && now - lastAt < 900; lastTag = tag; lastAt = now; changed = true; if (same) return; undo.addLast(p.json()); if (undo.size > 60) undo.removeFirst(); redo.clear() }
    fun undo() = swap(undo, redo, "Undo", "Nothing to undo"); fun redo() = swap(redo, undo, "Redo", "Nothing to redo")
    private fun swap(a: ArrayDeque<String>, b: ArrayDeque<String>, ok: String, no: String) { val s = a.removeLastOrNull(); if (s == null) { say(no); return }; b.addLast(p.json()); val old = p; p = Project.parse(s); lastTag = ""; for (i in 0 until BUSES) Native.setAll(h, i, p.v(i)); for (i in 0 until TRACKS) { for (k in 0 until SCENES) Loader.clip(h, i, k, p.tracks[i].clips[k]); for (k in 0 until PADS) if (old.tracks[i].samples[k] != p.tracks[i].samples[k]) Loader.sample(h, i, k, p.tracks[i].samples[k], samples); Native.cmd(h, Native.FREE, i, 0, 0f) }; song(); flags(); say(ok); version++ }

    // ---- values ----
    fun spec(b: Int, id: Int) = Params.spec(b, id, p.v(b)); fun get(b: Int, id: Int) = p.v(b)[id]
    /** What is heard right now: automation moves knobs on the screen too. */
    fun shown(b: Int, id: Int) = if (b == seenBus && b < TRACKS && live.auto[id]) live.values[id] else get(b, id)
    fun automated(b: Int, id: Int) = b < TRACKS && id < NP && (p.tracks[b].clips.getOrNull(live.slot(b).let { if (it < 0) slot[b] else it })?.lanes?.containsKey(id) == true)
    fun set(b: Int, id: Int, v: Float) {
        val s = spec(b, id); val x = s.fit(v); if (x == p.v(b)[id]) return; mark("v$b.$id"); val a = p.v(b)
        if (id in P.FX until P.FX + 40 && (id - P.FX) % 10 == 0) { Params.load(a, (id - P.FX) / 10, x.toInt()); for (i in 0..9) Native.set(h, b, id + i, a[id + i], false); version++; return }
        a[id] = x; if (id == P.T_TYPE || s.names != null) version++; val recording = rec && live.playing && b < TRACKS; Native.set(h, b, id, x, !recording); if (recording) record(b, id, x)
    }
    fun reset(b: Int, id: Int) { if (automated(b, id)) { mark(); for (c in p.tracks[b].clips) c?.lanes?.remove(id); for (i in 0 until SCENES) pushClip(b, i); say("Automation removed") } else set(b, id, spec(b, id).def) }
    fun pushValues(b: Int) { Native.setAll(h, b, p.v(b)); version++ }

    // ---- automation recording ----
    private var recId = -1; private var recBus = -1; private var recStep = -1; private val late = HashSet<Int>()
    /** The clip that sounds on a track and the place in it, or null. */
    fun heard(b: Int): Pair<Int, Int>? { if (!live.playing) return null; if (!p.songMode) { val s = live.slot(b); return if (s >= 0 && p.tracks[b].clips[s] != null) s to live.clipPos(b).toInt() else null }; val bar = (live.pos / BAR).toInt(); val k = p.tracks[b].blocks.lastOrNull { bar >= it.bar && bar < it.bar + it.bars } ?: return null; return if (p.tracks[b].clips[k.clip] != null) k.clip to live.clipPos(b).toInt() else null }
    private fun record(b: Int, id: Int, x: Float) { val (s, pos) = heard(b) ?: return; val c = p.tracks[b].clips[s]!!; val l = c.lane(id); val st = (pos / STEP).coerceIn(0, l.size - 1); if (recId == id && recBus == b && recStep >= 0) { var k = recStep; var n = 0; while (k != st && n++ < 8) { k = (k + 1) % l.size; l[k] = x } }; l[st] = x; recId = id; recBus = b; recStep = st; late.add(b * 100 + s) }

    // ---- transport ----
    fun play(from: Int = 0) { val cnt = rec && countIn && from == 0; Native.cmd(h, Native.PLAY, 0, if (cnt) -BAR else from * BAR, 0f) }
    fun stop() { Native.cmd(h, Native.STOP, 0, 0, 0f); if (rec) { rec = false; flags() } }
    fun toggle() { if (live.playing) stop() else play(if (p.songMode) songStart else 0) }
    var songStart = 0
    fun seek(bar: Int) { songStart = bar.coerceAtLeast(0); if (live.playing && p.songMode) Native.cmd(h, Native.SEEK, 0, songStart * BAR, 0f) }
    /** Turns recording on; from standstill it also starts playing the selected clip, which is made if the place is empty. */
    fun toggleRec() {
        rec = !rec; recStep = -1; if (rec) { mark(); for (i in 0 until TRACKS) Native.cmd(h, Native.FREE, i, 0, 0f)
            if (!p.songMode) { val s = slot[track]; if (t.clips[s] == null) { t.clips[s] = Clip(BAR * if (t.drum) 1 else 2); pushClip(track, s); version++ }; if (live.slot(track) != s) launch(track, s) }; flags(); if (!live.playing) play(if (p.songMode) songStart else 0) } else flags()
    }
    fun launch(i: Int, s: Int) = Native.cmd(h, Native.LAUNCH, i, s, 0f)
    fun scene(s: Int) { for (i in 0 until TRACKS) { if (p.tracks[i].clips[s] != null) { launch(i, s); slot[i] = s } else launch(i, -1) }; if (!live.playing) { if (p.songMode) setSong(false); play() } }
    fun stopAll() { for (i in 0 until TRACKS) launch(i, -1) }
    fun setSong(on: Boolean) { p.songMode = on; flags(); if (live.playing) { stop(); play(if (on) songStart else 0) }; version++ }
    fun setBpm(v: Float) { mark("bpm"); p.bpm = ((v * 10).roundToInt() / 10f).coerceIn(40f, 240f); flags() }
    fun setSwing(v: Float) { mark("swing"); p.swing = v.coerceIn(0f, 1f); flags() }
    fun setMetro(on: Boolean) { metro = on; prefs.edit().putBoolean("metro", on).apply(); flags() }
    fun setQuant(q: Int) { p.quant = q; flags() }
    /** The picture on the TAPE page shows the master, whatever is selected. */
    var watchMaster = false; set(v) { field = v; Native.scopeOf(h, if (v) MASTER else bus) }
    fun tapeStop(on: Boolean) = Native.tapeStop(h, on)

    // ---- clips and song ----
    fun pushClip(i: Int, s: Int) = Loader.clip(h, i, s, p.tracks[i].clips[s])
    /** Changes the selected clip (making it first when needed) as one undo step. */
    fun edit(tag: String = "", make: Boolean = true, f: (Clip) -> Unit) { val s = slot[track]; if (t.clips[s] == null && !make) return; mark(tag); val c = t.clips[s] ?: Clip(BAR * if (t.drum) 1 else 2).also { t.clips[s] = it; version++ }; f(c); pushClip(track, s) }
    fun putClip(i: Int, s: Int, c: Clip?) { mark(); p.tracks[i].clips[s] = c; pushClip(i, s); song(); version++ }
    fun song() { Loader.song(h, p, true) }
    fun editSong(tag: String = "", f: () -> Unit) { mark(tag); f(); for (q in p.tracks) q.blocks.sortBy { it.bar }; song() }
    /** Lets the selected clip sound like [c] without changing the project; null brings the real one back. */
    fun preview(c: Clip?) { val s = slot[track]; Loader.clip(h, track, s, c ?: t.clips[s]); previewing = c != null; if (c != null) { if (p.songMode) { p.songMode = false; flags() }; Native.cmd(h, Native.LAUNCH, track, s, 0f); if (!live.playing) Native.cmd(h, Native.PLAY, 0, 0, 0f) } }
    var previewing = false; private set

    // ---- playing ----
    private val down = HashMap<Int, Pair<Int, List<Int>>>()
    /** The notes that pad [i] of 16 plays on a synth track. */
    fun padNotes(i: Int, tr: Track = t): List<Int> = if (tr.chords) Theory.voices(listOf(Chord(i % 8, if (i < 8) 0 else 1)), p.root, p.sc, (tr.octave - 1).coerceAtLeast(1), false)[0].map { it.coerceIn(0, 127) } else listOf((if (p.lock) Theory.degree(i, tr.octave, p.root, p.sc) else (tr.octave + 1) * 12 + p.root + i).coerceIn(0, 127))
    /** [key] identifies the finger or button, so that the same notes are let go again even if settings changed meanwhile. */
    fun padDown(key: Int, i: Int, vel: Float = velocity / 127f) { padUp(key); if (t.drum) pad = i.coerceIn(0, 15); val n = if (t.drum) listOf(i) else padNotes(i); down[key] = track to n; for (x in n) Native.cmd(h, Native.NOTE_ON, track, x, vel) }
    fun padUp(key: Int) { val (i, n) = down.remove(key) ?: return; for (x in n) Native.cmd(h, Native.NOTE_OFF, i, x, 0f) }
    fun allUp() { for (k in down.keys.toList()) padUp(k) }
    fun isDown(i: Int) = down.values.any { (tr, n) -> tr == track && n == if (t.drum) listOf(i) else padNotes(i) }
    /** Plays notes for a moment, to hear what was just put down. */
    fun blip(n: List<Int>, vel: Float = .7f, ms: Long = 220) { val i = track; for (x in n) Native.cmd(h, Native.NOTE_ON, i, x, vel); ui.postDelayed({ for (x in n) Native.cmd(h, Native.NOTE_OFF, i, x, 0f) }, ms) }
    fun panic() { down.clear(); Native.cmd(h, Native.PANIC, 0, 0, 0f); say("All sound off") }

    // ---- once per frame ----
    private val got = IntArray(6); private var retryAt = 0L; private var saveAt = System.currentTimeMillis(); private var seenBus = 0
    fun frame() {
        Native.state(h, bus, live.f); if (watchMaster) Native.scope(h, live.scope); Native.values(h, bus, live.values, live.auto); seenBus = bus; val now = System.currentTimeMillis()
        while (Native.taken(h, got)) { val c = p.tracks[got[0]].clips[got[1]] ?: continue; val q = recSnap; var st = if (q > 0) (got[2] + q / 2) / q * q else got[2]; st %= c.len; val len = if (q > 0 && !p.tracks[got[0]].drum) maxOf(q / 2, got[3]) else maxOf(6, got[3]); c.notes.removeAll { it.start == st && it.pitch == got[4] }; c.notes.add(Note(st, minOf(len, c.len), got[4], got[5].coerceIn(1, 127))); late.add(got[0] * 100 + got[1]); changed = true }
        if (late.isNotEmpty()) { for (k in late) pushClip(k / 100, k % 100); late.clear() }
        if (rec && !live.playing && wasPlaying) { rec = false; flags() }; wasPlaying = live.playing
        if (Native.lost() && now > retryAt) { retryAt = now + 1000; if (Native.start(h)) say("Audio output changed") }
        if (changed && now - saveAt > 30000 && !live.playing) { saveAt = now; save(auto) }
    }
    private var wasPlaying = false

    // ---- sounds and files ----
    fun preset(i: Int, x: Preset) { mark(); Presets.apply(p.tracks[i], x); pushValues(i) }
    fun setSample(pad: Int, name: String?) { mark(); val b = P.drum(pad, 0); t.samples[pad] = name; Loader.sample(h, track, pad, name, samples); if (name != null && t.v[b].toInt() != Params.SAMPLE) { t.v[b] = Params.SAMPLE.toFloat(); t.v[b + 1] = 0f; t.v[b + 2] = 1f; t.v[b + 3] = 0f; t.v[b + 4] = 0f }; pushValues(track) }
    fun import(uri: Uri, pad: Int) { val i = track; say("Reading the sample..."); thread { try { val n = samples.import(uri); samples.get(n); ui.post { if (track == i) { setSample(pad, n); blip(listOf(pad)) }; say("Loaded ${n.removeSuffix(".wav")}") } } catch (e: Exception) { ui.post { say("Could not read this file: ${e.message}") } } } }
    /** Writes the open project and its samples to one file, for another device. */
    fun saveBundle(uri: Uri) { val j = p.json(); thread { val m = try { Bundle.check(Bundle.names(Project.parse(j)), samples.dir); (ctx.contentResolver.openOutputStream(uri, "wt") ?: throw java.io.IOException("no access")).use { Bundle.write(it, j, samples.dir) }; "Saved to a file. Samples are in it too" } catch (e: Exception) { "Could not save: ${e.message}" }; ui.post { say(m) } } }
    private var opening = 0
    /** The screen stays usable while the file is read, so only the newest request counts, and only if the project is still the same. */
    fun openBundle(uri: Uri) { say("Opening..."); val mine = ++opening; val now = p; val was = p.json(); thread { try { val q = (ctx.contentResolver.openInputStream(uri) ?: throw java.io.IOException("no access")).use { Bundle.read(it, samples.dir) }; for (n in Bundle.names(q)) samples.get(n) // decoded here, so that the screen does not wait for it
        ui.post { if (mine != opening) Unit else if (p !== now || was != p.json()) say("Not opened, because the project changed meanwhile. Try again") else { open(q); changed = true; say("Opened ${q.name}") } } } catch (e: Exception) { ui.post { if (mine == opening) say("This file could not be opened: ${e.message}") } } } }
    fun export(stems: Boolean) {
        if (busy != null) return; val e = Export(ctx, Project.parse(p.json()), samples); busy = e; val s = IntArray(TRACKS) { live.slot(it).let { x -> if (x >= 0) x else slot[it] } }
        thread(priority = Thread.MIN_PRIORITY + 2) { val m = try { val f = e.run(s, stems); if (e.cancelled) "Export cancelled" else if (f.size == 1) "Saved to Music/SoundPad: ${f[0]}" else "Saved ${f.size} files to Music/SoundPad" } catch (x: Exception) { "Export failed: ${x.message}" }; ui.post { busy = null; say(m); version++ } }; version++
    }
}
