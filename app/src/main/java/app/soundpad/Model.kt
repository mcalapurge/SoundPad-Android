package app.soundpad

import org.json.JSONArray
import org.json.JSONObject

/** Times are in ticks, 96 to the beat; velocity is 1..127. On drum tracks the pitch is the pad number. */
data class Note(var start: Int, var len: Int, var pitch: Int, var vel: Int = 100)

/** A looped pattern. [lanes] holds recorded or drawn knob movements: one value per 16th step, NaN where nothing was recorded. */
class Clip(var len: Int = BAR, val notes: ArrayList<Note> = ArrayList(), val lanes: LinkedHashMap<Int, FloatArray> = LinkedHashMap()) {
    val steps get() = len / STEP
    fun lane(id: Int) = lanes.getOrPut(id) { FloatArray(steps) { Float.NaN } }
    fun resize(n: Int) { len = n; for ((k, v) in lanes.toMap()) lanes[k] = FloatArray(steps) { v.getOrElse(it) { Float.NaN } } }
    /** Repeats the content to twice the length. */
    fun double() { val old = len; for (n in notes.filter { it.start < old }) notes.add(n.copy(start = n.start + old)); val l = lanes.mapValues { it.value.copyOf() }; len = old * 2; for ((k, v) in l) lanes[k] = FloatArray(steps) { v[it % v.size] } }
    fun copy() = Clip(len, ArrayList(notes.map { it.copy() }), LinkedHashMap(lanes.mapValues { it.value.copyOf() }))
}
/** A clip placed on the timeline; [bar] and [bars] count whole bars. */
data class Block(var bar: Int, var bars: Int, var clip: Int)

class Track(var name: String, var color: Int) {
    val v = FloatArray(NP); val clips = arrayOfNulls<Clip>(SCENES); val samples = arrayOfNulls<String>(PADS); val blocks = ArrayList<Block>(); var preset = ""; var octave = 4; var chords = false
    val drum get() = v[P.T_TYPE] > .5f
}

class Project {
    var name = "Untitled"; var bpm = 124f; var swing = 0f; var root = 9; var scale = 0; var lock = true; var quant = BAR; var songMode = false; var loop = false; var loopA = 0; var loopB = 4
    val tracks = List(TRACKS) { Track("Track ${it + 1}", it) }; val buses = List(3) { FloatArray(NP) }; var chords: List<Chord> = listOf(Chord(0), Chord(5), Chord(2), Chord(6))
    val sc get() = Theory.SCALES[scale]
    init { for (i in 0 until TRACKS) Params.defaults(i).copyInto(tracks[i].v); for (i in 0 until 3) Params.defaults(MASTER + i).copyInto(buses[i]) }
    fun v(b: Int) = if (b < TRACKS) tracks[b].v else buses[b - MASTER]
    fun busName(b: Int) = if (b < TRACKS) tracks[b].name else listOf("Master", "Return A", "Return B")[b - MASTER]
    /** First bar after everything on the timeline. */
    val songBars get() = tracks.maxOf { t -> t.blocks.maxOfOrNull { it.bar + it.bars } ?: 0 }

    fun json(): String {
        fun vals(b: Int): JSONObject { val d = Params.defaults(b); val v = v(b); val o = JSONObject(); for (i in 0 until NP) if (v[i] != d[i]) o.put("$i", (v[i] * 10000f).let { Math.round(it) / 10000.0 }); return o }
        val o = JSONObject().put("v", 1).put("name", name).put("bpm", bpm.toDouble()).put("swing", swing.toDouble()).put("root", root).put("scale", scale).put("lock", lock).put("quant", quant).put("song", songMode).put("loop", loop).put("loopA", loopA).put("loopB", loopB)
        o.put("chords", JSONArray(chords.map { JSONArray(listOf(it.degree, it.type, it.inversion)) })); o.put("buses", JSONArray(List(3) { vals(MASTER + it) }))
        o.put("tracks", JSONArray(tracks.mapIndexed { i, t -> val cs = JSONObject()
            t.clips.forEachIndexed { s, c -> if (c != null) { val n = JSONArray(); for (x in c.notes) { n.put(x.start); n.put(x.len); n.put(x.pitch); n.put(x.vel) }; val l = JSONObject(); for ((k, f) in c.lanes) l.put("$k", JSONArray(f.map { if (it.isNaN()) JSONObject.NULL else Math.round(it * 10000f) / 10000.0 })); cs.put("$s", JSONObject().put("len", c.len).put("n", n).put("l", l)) } }
            val sm = JSONObject(); t.samples.forEachIndexed { k, f -> if (f != null) sm.put("$k", f) }
            JSONObject().put("name", t.name).put("color", t.color).put("preset", t.preset).put("octave", t.octave).put("chords", t.chords).put("p", vals(i)).put("clips", cs).put("samples", sm).put("blocks", JSONArray(t.blocks.flatMap { listOf(it.bar, it.bars, it.clip) })) })); return o.toString()
    }
    companion object {
        /** Reads a saved project. Values outside their range are pulled back in, so a damaged file cannot harm the sound. */
        fun parse(text: String): Project {
            val o = JSONObject(text); val p = Project(); p.name = o.optString("name", "Untitled"); p.bpm = o.optDouble("bpm", 124.0).toFloat().coerceIn(40f, 240f); p.swing = o.optDouble("swing", 0.0).toFloat().coerceIn(0f, 1f); p.root = o.optInt("root").coerceIn(0, 11); p.scale = o.optInt("scale").coerceIn(0, Theory.SCALES.size - 1); p.lock = o.optBoolean("lock", true); p.quant = o.optInt("quant", BAR).coerceIn(0, BAR * 8); p.songMode = o.optBoolean("song"); p.loop = o.optBoolean("loop"); p.loopA = o.optInt("loopA").coerceAtLeast(0); p.loopB = o.optInt("loopB", 4).coerceAtLeast(p.loopA + 1)
            o.optJSONArray("chords")?.let { a -> if (a.length() > 0) p.chords = List(a.length()) { a.getJSONArray(it).let { c -> Chord(c.getInt(0), c.getInt(1).coerceIn(0, Theory.CHORDS.size - 1), c.getInt(2)) } } }
            fun vals(b: Int, q: JSONObject) { val v = p.v(b); val ids = q.keys().asSequence().mapNotNull { it.toIntOrNull() }.filter { it in 0 until NP }.toList(); val first = { i: Int -> i >= P.DRUM && (i - P.DRUM) % 10 == 0 || i in P.FX until P.FX + 40 && (i - P.FX) % 10 == 0 }; for (i in ids.sortedBy { !first(it) }) { val x = q.optDouble("$i").toFloat(); if (x.isFinite()) v[i] = Params.spec(b, i, v).fit(x) } }
            o.optJSONArray("buses")?.let { a -> for (i in 0 until minOf(3, a.length())) vals(MASTER + i, a.getJSONObject(i)) }; val ts = o.getJSONArray("tracks")
            for (i in 0 until minOf(TRACKS, ts.length())) { val q = ts.getJSONObject(i); val t = p.tracks[i]; t.name = q.optString("name", t.name); t.color = q.optInt("color", i).coerceIn(0, 15); t.preset = q.optString("preset"); t.octave = q.optInt("octave", 4).coerceIn(0, 8); t.chords = q.optBoolean("chords"); vals(i, q.getJSONObject("p"))
                q.optJSONObject("clips")?.let { cs -> for (k in cs.keys()) { val s = k.toIntOrNull() ?: continue; if (s !in 0 until SCENES) continue; val c = cs.getJSONObject(k); val cl = Clip(c.optInt("len", BAR).coerceIn(STEP, BAR * 16) / STEP * STEP); val n = c.getJSONArray("n"); for (x in 0 until n.length() / 4) cl.notes.add(Note(n.getInt(x * 4).coerceAtLeast(0), n.getInt(x * 4 + 1).coerceAtLeast(1), n.getInt(x * 4 + 2).coerceIn(0, 127), n.getInt(x * 4 + 3).coerceIn(1, 127))); c.optJSONObject("l")?.let { l -> for (id in l.keys()) { val a = l.getJSONArray(id); val num = id.toIntOrNull() ?: continue; if (num in 0 until NP) cl.lanes[num] = FloatArray(cl.steps) { x -> if (x >= a.length() || a.isNull(x)) Float.NaN else a.getDouble(x).toFloat() } } }; t.clips[s] = cl } }
                q.optJSONObject("samples")?.let { s -> for (k in s.keys()) k.toIntOrNull()?.let { if (it in 0 until PADS) t.samples[it] = s.getString(k) } }; q.optJSONArray("blocks")?.let { b -> for (x in 0 until b.length() / 3) t.blocks.add(Block(b.getInt(x * 3).coerceAtLeast(0), b.getInt(x * 3 + 1).coerceAtLeast(1), b.getInt(x * 3 + 2).coerceIn(0, SCENES - 1))) } }
            return p
        }
    }
}
