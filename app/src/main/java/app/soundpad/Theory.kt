package app.soundpad

import kotlin.math.abs
import kotlin.random.Random

/** Scales, chords, note suggestions, and the makers on the IDEAS page. Nothing in here touches Android, so it can all be tested. */
class Scale(val name: String, vararg val steps: Int)

/** A chord on step [degree] of the key. [type] is an index into [Theory.CHORDS]. */
data class Chord(val degree: Int, val type: Int = 0, val inversion: Int = 0)

object Theory {
    val NAMES = listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
    val SCALES = listOf(Scale("Minor", 0, 2, 3, 5, 7, 8, 10), Scale("Major", 0, 2, 4, 5, 7, 9, 11), Scale("Dorian", 0, 2, 3, 5, 7, 9, 10), Scale("Phrygian", 0, 1, 3, 5, 7, 8, 10), Scale("Lydian", 0, 2, 4, 6, 7, 9, 11), Scale("Mixolydian", 0, 2, 4, 5, 7, 9, 10), Scale("Harmonic Min", 0, 2, 3, 5, 7, 8, 11), Scale("Melodic Min", 0, 2, 3, 5, 7, 9, 11), Scale("Phrygian Dom", 0, 1, 4, 5, 7, 8, 10), Scale("Minor Penta", 0, 3, 5, 7, 10), Scale("Major Penta", 0, 2, 4, 7, 9), Scale("Blues", 0, 3, 5, 6, 7, 10), Scale("Chromatic", 0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11))
    val CHORDS = listOf("Triad", "7th", "9th", "Sus 2", "Sus 4", "Power", "6th", "Add 9")
    private val STACK = listOf(intArrayOf(0, 2, 4), intArrayOf(0, 2, 4, 6), intArrayOf(0, 2, 4, 6, 8), intArrayOf(0, 1, 4), intArrayOf(0, 3, 4), intArrayOf(0, 4, 7), intArrayOf(0, 2, 4, 5), intArrayOf(0, 2, 4, 8))
    fun name(p: Int) = NAMES[((p % 12) + 12) % 12] + (p / 12 - 1)
    fun inScale(p: Int, root: Int, s: Scale) = (((p - root) % 12) + 12) % 12 in s.steps
    /** Nearest note of the scale; ties go down. */
    fun snap(p: Int, root: Int, s: Scale): Int { for (d in 0..6) { if (inScale(p - d, root, s)) return p - d; if (inScale(p + d, root, s)) return p + d }; return p }
    /** Next note of the scale above or below [p]. */
    fun step(p: Int, dir: Int, root: Int, s: Scale): Int { var q = p + dir; while (q in 0..127 && !inScale(q, root, s)) q += dir; return q.coerceIn(0, 127) }
    /** Note number of scale step [d] (may be negative or beyond one octave) counted from the root in octave [oct]. */
    fun degree(d: Int, oct: Int, root: Int, s: Scale): Int { val n = s.steps.size; return (oct + 1) * 12 + root + Math.floorDiv(d, n) * 12 + s.steps[Math.floorMod(d, n)] }
    /** Chords need seven notes to be built from; shorter scales borrow them from the closest full one. */
    fun full(s: Scale): Scale = if (s.steps.size == 7) s else if (4 in s.steps && 3 !in s.steps) SCALES[1] else SCALES[0]

    fun chord(c: Chord, root: Int, scale: Scale, oct: Int = 3): List<Int> { val s = full(scale); val n = STACK[c.type].map { degree(c.degree + it, oct, root, s) }.toMutableList(); repeat(c.inversion.coerceIn(0, n.size - 1)) { n.add(n.removeAt(0) + 12) }; return n.sorted() }
    /** A chord whose lowest note is [p]; outside the scale it is moved onto it first. */
    fun stackOn(p: Int, type: Int, root: Int, scale: Scale): List<Int> { val s = full(scale); val q = snap(p, root, s); var d = (q / 12 - 1) * 7 - 7; while (degree(d, 0, root, s) < q) d++; return STACK[type].map { degree(d + it, 0, root, s) }.filter { it in 0..127 } }
    fun chordName(c: Chord, root: Int, scale: Scale): String {
        val s = full(scale); val r = degree(c.degree, 3, root, s); val third = degree(c.degree + 2, 3, root, s) - r; val fifth = degree(c.degree + 4, 3, root, s) - r; val sev = degree(c.degree + 6, 3, root, s) - r
        val q = if (third == 3) (if (fifth == 6) "dim" else "m") else if (fifth == 8) "aug" else ""; return NAMES[r % 12] + when (c.type) { 0 -> q; 1 -> q + if (sev == 11) "maj7" else "7"; 2 -> q + if (sev == 11) "maj9" else "9"; 3 -> "sus2"; 4 -> "sus4"; 5 -> "5"; 6 -> q + "6"; else -> q + "add9" }
    }
    fun roman(c: Chord, scale: Scale): String { val s = full(scale); val third = degree(c.degree + 2, 3, 0, s) - degree(c.degree, 3, 0, s); val r = listOf("I", "II", "III", "IV", "V", "VI", "VII")[Math.floorMod(c.degree, 7)]; return if (third == 3) r.lowercase() else r }

    /** Moves each chord to the inversion and octave closest to the one before, so the parts barely move. */
    fun voices(chords: List<Chord>, root: Int, scale: Scale, oct: Int, open: Boolean): List<List<Int>> {
        var last: List<Int>? = null
        return chords.map { c -> val base = chord(c.copy(inversion = 0), root, scale, oct); val options = ArrayList<List<Int>>(); var v = base; for (i in base.indices) { options.add(v); options.add(v.map { it - 12 }); v = (v.drop(1) + (v[0] + 12)).sorted() }
            val l = last; var best = if (l == null) (if (c.inversion > 0) chord(c, root, scale, oct) else base) else options.minByOrNull { o -> abs(o.average() - l.average()) + o.sumOf { n -> l.minOf { m -> abs(m - n) } } + abs(o.average() - ((oct + 1) * 12 + 6)) * .4 }!!
            last = best; if (open && best.size >= 3) best = (best.filterIndexed { i, _ -> i != 1 } + (best[1] + 12)).sorted(); best }
    }

    // ---- suggestions ----
    /** Chord steps that usually follow step [d], best first. */
    fun nextChords(d: Int, minor: Boolean): List<Int> = (if (minor) listOf(listOf(5, 3, 6, 2, 4), listOf(4, 0, 6), listOf(5, 6, 3, 0), listOf(0, 6, 4, 5), listOf(0, 5, 3), listOf(6, 2, 3, 0), listOf(0, 2, 5, 4)) else listOf(listOf(4, 5, 3, 1, 2), listOf(4, 3, 0), listOf(5, 3, 1), listOf(4, 0, 1, 5), listOf(0, 5, 3), listOf(3, 1, 4, 2), listOf(0, 5, 2)))[Math.floorMod(d, 7)]
    /**
     * How well each note 0..127 would sit next, 0..1. [before] is the melody so far (last note at the end), [sounding] what other parts play at
     * that moment, and [strong] whether it falls on a beat.
     */
    fun suggest(before: List<Int>, sounding: Collection<Int>, root: Int, s: Scale, strong: Boolean): FloatArray {
        val out = FloatArray(128); val last = before.lastOrNull(); val prev = before.getOrNull(before.size - 2); val pcs = sounding.map { it % 12 }.toSet(); val centre = if (before.isEmpty()) 66.0 else before.takeLast(8).average()
        for (p in 24..108) {
            if (!inScale(p, root, s)) continue; var v = .35f; val pc = p % 12
            if (pcs.isNotEmpty()) { if (pc in pcs) v += if (strong) .4f else .2f; if (pcs.any { val d = abs(it - pc); d == 1 || d == 11 }) v -= if (strong) .3f else .12f } else if (pc == root || pc == (root + 7) % 12) v += if (strong) .2f else .08f
            if (last != null) { val j = abs(p - last); v += when (j) { 0 -> -.05f; 1, 2 -> .3f; 3, 4 -> .2f; 5, 7 -> .1f; 12 -> 0f; else -> -.1f - j * .02f }; if (prev != null && abs(last - prev) > 4 && (p - last) * (last - prev) < 0 && j <= 4) v += .15f; if (before.takeLast(3).count { it == p } >= 2) v -= .2f } // after a leap, step back
            v -= (abs(p - centre) * .018).toFloat(); out[p] = v.coerceIn(0f, 1f)
        }
        val top = out.max(); if (top > 0) for (i in out.indices) out[i] /= top; return out
    }

    // ---- makers ----
    class Style(val name: String, val minor: List<List<Int>>, val major: List<List<Int>>, val type: Int)
    val STYLES = listOf(
        Style("Pop", listOf(listOf(0, 5, 2, 6), listOf(5, 6, 0, 0), listOf(0, 2, 5, 3)), listOf(listOf(0, 4, 5, 3), listOf(5, 3, 0, 4), listOf(0, 5, 3, 4)), 0),
        Style("House", listOf(listOf(0, 3, 0, 4), listOf(0, 6, 5, 6), listOf(3, 0, 6, 0)), listOf(listOf(0, 3, 5, 4), listOf(3, 4, 2, 5)), 1),
        Style("Trance", listOf(listOf(0, 5, 6, 2), listOf(5, 6, 0, 2), listOf(0, 3, 5, 6), listOf(0, 5, 2, 6)), listOf(listOf(5, 3, 0, 4), listOf(0, 4, 5, 3)), 0),
        Style("Techno", listOf(listOf(0, 0, 0, 1), listOf(0, 0, 5, 0), listOf(0, 0, 3, 3)), listOf(listOf(0, 0, 3, 0)), 1),
        Style("Lo-fi", listOf(listOf(3, 6, 2, 5), listOf(0, 3, 6, 2), listOf(5, 4, 0, 3)), listOf(listOf(1, 4, 0, 5), listOf(3, 2, 1, 0), listOf(0, 5, 1, 4)), 2),
        Style("Synthwave", listOf(listOf(0, 5, 6, 0), listOf(0, 2, 6, 5), listOf(5, 6, 0, 4)), listOf(listOf(3, 4, 5, 5), listOf(0, 5, 3, 4)), 0),
        Style("Ambient", listOf(listOf(0, 5, 0, 3), listOf(5, 2, 0, 6)), listOf(listOf(0, 3, 0, 5), listOf(3, 0, 1, 4)), 7),
        Style("Explore", emptyList(), emptyList(), 0))
    fun progression(style: Int, count: Int, type: Int, scale: Scale, seed: Int): List<Chord> {
        val r = Random(seed); val st = STYLES[style]; val minor = 3 in full(scale).steps; val set = if (minor) st.minor else st.major; val ty = if (type < 0) st.type else type
        val base = if (set.isNotEmpty()) set[r.nextInt(set.size)].toMutableList() else ArrayList<Int>().apply { add(0); while (size < 4) { val n = nextChords(last(), minor); add(n[minOf(r.nextInt(n.size), r.nextInt(n.size))]) } }
        val out = ArrayList<Int>(base); while (out.size < count) { val again = base.toMutableList(); val n = nextChords(again[again.size - 2], minor); again[again.size - 1] = n[r.nextInt(n.size)]; out.addAll(again) }
        return out.take(count).map { Chord(it, ty) }
    }
    val RHYTHMS = listOf("Held", "Halves", "Stabs", "Off-beat", "Pulse", "Push")
    private fun hits(rhythm: Int): List<IntArray> = when (rhythm) { 0 -> listOf(intArrayOf(0, 16)); 1 -> listOf(intArrayOf(0, 8), intArrayOf(8, 8)); 2 -> listOf(intArrayOf(0, 2), intArrayOf(3, 2), intArrayOf(6, 3), intArrayOf(11, 2), intArrayOf(14, 2)); 3 -> listOf(2, 6, 10, 14).map { intArrayOf(it, 2) }; 4 -> (0 until 16 step 2).map { intArrayOf(it, 1) }; else -> listOf(intArrayOf(0, 6), intArrayOf(6, 6), intArrayOf(12, 4)) }
    /** Each chord lasts one bar. */
    fun chordNotes(chords: List<Chord>, rhythm: Int, root: Int, s: Scale, oct: Int, open: Boolean): List<Note> { val out = ArrayList<Note>(); voices(chords, root, s, oct, open).forEachIndexed { b, v -> for (h in hits(rhythm)) for (p in v) out.add(Note(b * BAR + h[0] * STEP, h[1] * STEP, p.coerceIn(0, 127), if (h[0] == 0) 100 else 88)) }; return out }

    /** [density], [leaps] and [repeat] are 0..1. The tune is made from a short idea that returns, bends to the chord of each bar and ends at rest. */
    fun melody(chords: List<Chord>, bars: Int, density: Float, leaps: Float, repeat: Float, oct: Int, root: Int, s: Scale, seed: Int): List<Note> {
        val r = Random(seed); val out = ArrayList<Note>(); val grid = ArrayList<List<IntArray>>() // rhythm ideas of one bar: start, length in steps
        fun idea(): List<IntArray> { val l = ArrayList<IntArray>(); var x = if (r.nextFloat() < .25f) 2 else 0; while (x < 16) { val long = when { r.nextFloat() > density -> listOf(4, 6, 8, 3)[r.nextInt(4)]; r.nextFloat() < .6f -> 2; r.nextFloat() < .5f -> 3; else -> 1 }; val n = minOf(long, 16 - x); if (l.isEmpty() || r.nextFloat() > .18f) l.add(intArrayOf(x, if (r.nextFloat() < .3f) maxOf(1, n - 1) else n)); x += n }; return l }
        val a = idea(); val b = idea(); for (i in 0 until bars) grid.add(if (r.nextFloat() < repeat || i == 0) (if (i % 4 == 3) b else a) else idea())
        val shape = HashMap<Int, List<Int>>(); var at = listOf(0, 2, 4)[r.nextInt(3)]; val n = s.steps.size
        for (i in 0 until bars) {
            val ch = chords.getOrNull(i % maxOf(1, chords.size)); val tones = ch?.let { chord(it, root, s).map { p -> p % 12 }.toSet() } ?: setOf(root, (root + 7) % 12); val key = System.identityHashCode(grid[i]); val old = shape[key]; val rec = ArrayList<Int>()
            grid[i].forEachIndexed { k, h ->
                val strong = h[0] % 4 == 0; var d = if (old != null && r.nextFloat() < repeat) old.getOrElse(k) { at } else at + if (r.nextFloat() < leaps * .6f) listOf(-4, -3, 3, 4, 5)[r.nextInt(5)] else listOf(-2, -1, -1, 1, 1, 2, 0)[r.nextInt(7)]
                if (d > n + 3) d -= 3; if (d < -3) d += 3; if (strong) { for (q in listOf(0, 1, -1, 2, -2, 3)) if (degree(d + q, oct, root, s) % 12 in tones) { d += q; break } }
                if (i == bars - 1 && k == grid[i].lastIndex) for (q in listOf(0, -1, 1, -2, 2, 3, -3)) if (degree(d + q, oct, root, s) % 12 == root) { d += q; break }
                at = d; rec.add(d); out.add(Note(i * BAR + h[0] * STEP, h[1] * STEP, degree(d, oct, root, s).coerceIn(0, 127), if (strong) 104 else 82 + r.nextInt(14)))
            }; if (old == null) shape[key] = rec
        }
        return out
    }
    val BASSES = listOf("Root", "Octaves", "Off-beat", "Rolling", "Acid", "Walking", "Reggaeton")
    fun bass(chords: List<Chord>, bars: Int, style: Int, oct: Int, root: Int, s: Scale, seed: Int): List<Note> {
        val r = Random(seed); val out = ArrayList<Note>(); fun add(bar: Int, st: Int, len: Float, p: Int, v: Int) { out.add(Note(bar * BAR + st * STEP, (len * STEP).toInt(), p.coerceIn(0, 127), v)) }
        val acid = List(16) { Triple(r.nextFloat() < .72f || it == 0, listOf(0, 0, 0, 12, 7, 3, 10, -2)[r.nextInt(8)], r.nextFloat()) }; val f = full(s)
        for (b in 0 until bars) { val c = chords.getOrNull(b % maxOf(1, chords.size)) ?: Chord(0); val low = degree(Math.floorMod(c.degree, 7), oct, root, f).let { if (it > (oct + 1) * 12 + 9) it - 12 else it }; val next = chords.getOrNull((b + 1) % maxOf(1, chords.size)) ?: c
            when (style) {
                0 -> for (i in listOf(0, 6, 8, 14)) add(b, i, if (i % 8 == 0) 5f else 2f, low, 100); 1 -> for (i in 0 until 16 step 2) add(b, i, 1.6f, low + if (i % 4 == 2) 12 else 0, if (i % 4 == 2) 88 else 104); 2 -> for (i in listOf(2, 6, 10, 14)) add(b, i, 1.8f, low, 104)
                3 -> for (i in 0 until 16) if (i % 4 != 0) add(b, i, .8f, low + if (i == 15 && r.nextBoolean()) 12 else 0, if (i % 4 == 2) 108 else 84); 4 -> acid.forEachIndexed { i, (on, iv, x) -> if (on) add(b, i, if (x > .7f) 1.3f else .6f, snap(low + iv, root, s), if (x < .25f) 124 else 84) }
                5 -> { val t = degree(Math.floorMod(next.degree, 7), oct, root, f); val fifth = degree(c.degree + 4, oct, root, f).let { if (it - low > 12) it - 12 else it }; val third = degree(c.degree + 2, oct, root, f).let { if (it - low > 12) it - 12 else it }; listOf(low, third, fifth, step(t, if (r.nextBoolean()) 1 else -1, root, s)).forEachIndexed { i, p -> add(b, i * 4, 3.6f, p, if (i == 0) 104 else 92) } }
                else -> for (i in listOf(0, 3, 6, 8, 11, 14)) add(b, i, 2f, low + if (i == 11) 12 else 0, if (i % 8 == 0) 106 else 88) } }
        return out
    }
    val GROOVES = listOf("House", "Techno", "Trance", "Hip-hop", "Trap", "Drum & Bass", "Electro", "Breakbeat", "Lo-fi", "Reggaeton")
    /** Steps per pad of the standard kit: kick 0, snare 1, closed hat 2, open hat 3, clap 6, rim 7, low tom 8, conga 11, shaker 13, ride 14. */
    private val PATTERNS: List<Map<Int, String>> = listOf(
        mapOf(0 to "x...x...x...x...", 6 to "....x.......x...", 2 to "x.o.x.o.x.o.x.o.", 3 to "..x...x...x...x.", 13 to "oooooooooooooooo"), mapOf(0 to "x...x...x...x...", 7 to "...x..x....x..x.", 2 to "..x...x...x...x.", 6 to "............x...", 14 to "o.o.o.o.o.o.o.o."), mapOf(0 to "x...x...x...x...", 6 to "....x.......x...", 3 to "..x...x...x...x.", 2 to "xoxoxoxoxoxoxoxo"),
        mapOf(0 to "x..x......x.....", 1 to "....x.......x...", 2 to "x.o.x.o.x.o.x.oo"), mapOf(0 to "x.....x...x.....", 1 to "........x.......", 2 to "x.x.x.xxx.x.xoxo", 6 to "........x......."), mapOf(0 to "x.........x.....", 1 to "....x..o.o..x..o", 2 to "x.x.x.x.x.x.x.x."), mapOf(0 to "x..x..x...x..x..", 1 to "....x.......x...", 2 to "xoxoxoxoxoxoxoxo", 12 to "..x.....x..x...."),
        mapOf(0 to "x.x.......x..x..", 1 to "....x..o.o..x..o", 3 to "..............x.", 2 to "x.x.x.x.x.x.x..."), mapOf(0 to "x......x..x.....", 1 to "....x.......x..o", 2 to "x.oxx.o.x.oxx.o."), mapOf(0 to "x...x...x...x...", 1 to "...x..x....x..x.", 2 to "x.o.x.o.x.o.x.o."))
    fun drums(style: Int, bars: Int, busy: Float, seed: Int): List<Note> {
        val r = Random(seed); val out = ArrayList<Note>(); val extra = listOf(2, 7, 11, 13, 1).shuffled(r)
        for (b in 0 until bars) { for ((pad, row) in PATTERNS[style]) row.forEachIndexed { i, c -> val need = if (c == 'x') 0f else .35f; if (c != '.' && busy >= need * r.nextFloat() * 1.4f) out.add(Note(b * BAR + i * STEP, STEP / 2, pad, if (c == 'x') 108 - r.nextInt(8) else 62 + r.nextInt(16))) }
            for (i in 0 until 16) if (r.nextFloat() < (busy - .4f) * .28f) { val p = extra[r.nextInt(2)]; if (out.none { it.start == b * BAR + i * STEP && it.pitch == p }) out.add(Note(b * BAR + i * STEP, STEP / 2, p, 50 + r.nextInt(30))) }
            if (bars > 1 && b == bars - 1 && busy > .3f) { out.removeAll { it.start >= b * BAR + 12 * STEP && it.pitch in listOf(1, 6) }; for (i in 12 until 16) if (r.nextFloat() < .5f + busy * .5f) out.add(Note(b * BAR + i * STEP, STEP / 2, listOf(1, 10, 9, 8)[i - 12], 80 + (i - 12) * 10)) } }
        return out.distinctBy { it.start to it.pitch }.sortedBy { it.start }
    }
}
