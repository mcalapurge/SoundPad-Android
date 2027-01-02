package app.soundpad

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class LogicTest {
    private val minor = Theory.SCALES[0]; private val major = Theory.SCALES[1]

    @Test fun chordsAreNamedAndBuiltCorrectly() {
        assertEquals(listOf(57, 60, 64), Theory.chord(Chord(0), 9, minor)); assertEquals("Am", Theory.chordName(Chord(0), 9, minor)); assertEquals("F", Theory.chordName(Chord(5), 9, minor))
        assertEquals("Bdim", Theory.chordName(Chord(6), 0, major)); assertEquals("G7", Theory.chordName(Chord(4, 1), 0, major)); assertEquals("Cmaj7", Theory.chordName(Chord(0, 1), 0, major)); assertEquals(listOf(60, 64, 67), Theory.stackOn(60, 0, 0, major)); assertEquals(listOf(69, 72, 76), Theory.stackOn(69, 0, 9, minor))
    }
    @Test fun degreesAndSnapStayInScale() {
        for (s in Theory.SCALES) for (root in 0..11) { for (d in -10..20) assertTrue(Theory.inScale(Theory.degree(d, 4, root, s), root, s)); for (p in 20..100) { assertTrue(Theory.inScale(Theory.snap(p, root, s), root, s)); assertTrue(Theory.step(p, 1, root, s) > p) } }
    }
    @Test fun voicesMoveLittle() { val v = Theory.voices(listOf(Chord(0), Chord(5), Chord(2), Chord(6)), 9, minor, 3, false); for (i in 1 until v.size) assertTrue(kotlin.math.abs(v[i].average() - v[i - 1].average()) < 5) }
    @Test fun makersFillClipsInsideTheScale() {
        for (seed in 1..60) for ((k, s) in Theory.SCALES.withIndex()) {
            val ch = Theory.progression(seed % Theory.STYLES.size, 4, -1, s, seed); assertEquals(4, ch.size); val m = Theory.melody(ch, 4, .6f, .5f, .7f, 4, seed % 12, s, seed)
            assertTrue("scale $k seed $seed", m.isNotEmpty()); for (n in m) { assertTrue(Theory.inScale(n.pitch, seed % 12, s)); assertTrue(n.start >= 0 && n.start + n.len <= 4 * BAR && n.len > 0) }
            for (b in Theory.BASSES.indices) for (n in Theory.bass(ch, 4, b, 1, seed % 12, s, seed)) assertTrue(n.start < 4 * BAR && n.pitch in 12..72)
            for (g in Theory.GROOVES.indices) { val d = Theory.drums(g, 2, .8f, seed); assertEquals(d.size, d.distinctBy { it.start to it.pitch }.size); assertTrue(d.all { it.pitch in 0 until PADS && it.start < 2 * BAR && it.vel in 1..127 }) } }
    }
    @Test fun suggestionsPreferChordTonesInKey() { val s = Theory.suggest(listOf(69, 71), setOf(60, 64, 67), 0, major, true); val best = s.indices.maxBy { s[it] }; assertTrue("$best", best % 12 in setOf(0, 4, 7)); assertEquals(0f, s[61], 0f) }
    @Test fun sameSeedSameTune() { val c = listOf(Chord(0)); assertEquals(Theory.melody(c, 4, .5f, .5f, .5f, 4, 0, minor, 9), Theory.melody(c, 4, .5f, .5f, .5f, 4, 0, minor, 9)) }

    @Test fun projectsSurviveSaving() {
        val p = Demo.make(); p.tracks[1].samples[3] = "Snap.wav"; p.tracks[2].clips[1]!!.lane(P.RES)[5] = .7f; val q = Project.parse(p.json()); assertEquals(p.json(), q.json()); assertEquals(p.tracks[2].clips[1]!!.notes, q.tracks[2].clips[1]!!.notes); assertTrue(q.tracks[2].clips[1]!!.lanes[P.RES]!![4].isNaN()); assertEquals(.7f, q.tracks[2].clips[1]!!.lanes[P.RES]!![5], 1e-4f)
        for (b in 0 until BUSES) for (i in 0 until NP) assertEquals("bus $b value $i", p.v(b)[i], q.v(b)[i], 1e-4f)
    }
    @Test fun damagedValuesArePulledBack() { val t = Demo.make().json().replace("\"bpm\":126", "\"bpm\":99999").replace(Regex("\"21\":(\\d)"), "\"21\":9$1"); val p = Project.parse(t); assertEquals(240f, p.bpm, 0f); for (x in p.tracks) assertTrue(x.v[P.CUT] in 0f..1f) }
    @Test fun everyValueHasASensibleSpec() { for (b in 0 until BUSES) { val v = Params.defaults(b); for (type in Params.FX.indices) { Params.load(v, 0, type); for (i in 0 until NP) { val s = Params.spec(b, i, v); assertTrue(s.min < s.max); assertTrue("$b $i ${s.name}", s.def in s.min..s.max); assertTrue(s.text(s.min).isNotEmpty() && s.text(s.max).isNotEmpty()) } } }; for (x in Presets.SYNTH + Presets.KITS) { val t = Track("", 0); Params.defaults(0).copyInto(t.v); Presets.apply(t, x); for ((id, v) in x.v.toMap()) assertEquals("${x.name} $id", v, t.v[id], 1e-5f) } }
    /** Numbers in Params.kt and core.h have to agree, or knobs would turn the wrong thing. */
    @Test fun numbersMatchTheEngine() {
        val src = File("src/main/cpp/core.h").readText().replace(Regex("//.*"), ""); var n = 0; val ids = HashMap<String, Int>(); for (e in src.substringAfter("enum P {").substringBefore("}").split(',')) { val x = e.trim(); if (x.isEmpty()) continue; if ('=' in x) n = x.substringAfter('=').trim().toInt(); ids[x.substringBefore('=').trim()] = n++ }
        val k = mapOf("A_TYPE" to P.A, "B_TYPE" to P.B, "SUB" to P.SUB, "F_TYPE" to P.F_TYPE, "CUT" to P.CUT, "F_KEY" to P.F_KEY, "AMP_A" to P.AMP_A, "FIL_R" to P.FIL_R, "L1_SHAPE" to P.L1, "L2_SHAPE" to P.L2, "MODE" to P.MODE, "GAIN" to P.GAIN, "ARP_GATE" to P.ARP_GATE, "HP_CUT" to P.HP_CUT, "HP_RES" to P.HP_RES, "T_TYPE" to P.T_TYPE, "VOL" to P.VOL, "SOLO" to P.SOLO, "FX0" to P.FX, "DRUM0" to P.DRUM, "ENV_PITCH" to P.ENV_PITCH); for ((a, b) in k) assertEquals(a, b, ids[a])
    }
    @Test fun clipsDoubleAndResize() { val c = Clip(BAR, arrayListOf(Note(0, 24, 60), Note(192, 24, 62))); c.lane(21)[3] = .5f; c.double(); assertEquals(4, c.notes.size); assertEquals(BAR * 2, c.len); assertEquals(.5f, c.lanes[21]!![19], 0f); c.resize(BAR); assertEquals(16, c.lanes[21]!!.size) }
    @Test fun wavRoundTrip() { val f = File.createTempFile("wav", ".wav"); val a = FloatArray(1000) { kotlin.math.sin(it / 9f) * .8f }; Wav.write(f, Pcm(a, a, 44100)); val b = Wav.read(f); assertEquals(44100, b.rate); for (i in a.indices) assertEquals(a[i], b.l[i], 1e-5f); f.delete() }
    private fun dirOf(n: String) = java.nio.file.Files.createTempDirectory(n).toFile()
    @Test fun bundlesCarrySamplesAndNeverReplaceADifferentOne() {
        val one = dirOf("one"); val two = dirOf("two"); fun tone(k: Float) = FloatArray(500) { kotlin.math.sin(it * k) }.let { Pcm(it, it, 44100) }
        Wav.write(File(one, "Hit.wav"), tone(.1f)); Wav.write(File(two, "Hit.wav"), tone(.2f)); val before = File(two, "Hit.wav").readBytes()
        val p = Demo.make(); p.tracks[0].samples[2] = "Hit.wav"; val o = java.io.ByteArrayOutputStream(); Bundle.write(o, p.json(), one)
        val q = Bundle.read(o.toByteArray().inputStream(), two); assertEquals("Hit 2.wav", q.tracks[0].samples[2]); assertArrayEquals(File(one, "Hit.wav").readBytes(), File(two, "Hit 2.wav").readBytes()); assertArrayEquals(before, File(two, "Hit.wav").readBytes())
        assertEquals("Hit 2.wav", Bundle.read(o.toByteArray().inputStream(), two).tracks[0].samples[2]); assertEquals(2, two.list()!!.size); assertEquals(p.json(), Bundle.read(p.json().byteInputStream(), two).json())
        // for the tests of the desktop app, and from it
        System.getenv("SOUNDPAD_EXCHANGE")?.let { d -> File(d, "from-android.soundpad").outputStream().use { Bundle.write(it, p.json(), one) }; val x = Bundle.read(File(d, "from-desktop.soundpad").inputStream(), dirOf("three")); assertEquals(p.json(), x.json()) }
        one.deleteRecursively(); two.deleteRecursively()
    }
    private fun zip(vararg e: Pair<String, ByteArray>): ByteArray { val o = java.io.ByteArrayOutputStream(); java.util.zip.ZipOutputStream(o).use { z -> for ((n, b) in e) { z.putNextEntry(java.util.zip.ZipEntry(n)); z.write(b); z.closeEntry() } }; return o.toByteArray() }
    private fun fails(f: () -> Unit) = try { f(); false } catch (_: java.io.IOException) { true }
    @Test fun damagedBundlesAreRefused() {
        val d = dirOf("bad"); val f = File(d, "T.wav"); val w = FloatArray(500) { .1f }; Wav.write(f, Pcm(w, w, 44100)); val good = f.readBytes(); f.delete(); val j = "project.json" to Demo.make().json().toByteArray()
        for (rate in listOf(-48000, 0, 999, Int.MAX_VALUE)) { val b = good.copyOf(); java.nio.ByteBuffer.wrap(b).order(java.nio.ByteOrder.LITTLE_ENDIAN).putInt(24, rate); assertTrue("$rate", fails { Bundle.read(zip(j, "samples/T.wav" to b).inputStream(), d) }); val g = File(d, "x"); g.writeBytes(b); assertTrue(runCatching { Wav.read(g) }.isFailure); g.delete() }
        // the same name twice; Java will not write that, so the second name is changed in the finished file
        val o = String(zip(j, "samples/A1.wav" to good, "samples/A2.wav" to good), Charsets.ISO_8859_1).replace("A2.wav", "A1.wav").toByteArray(Charsets.ISO_8859_1); assertTrue(fails { Bundle.read(o.inputStream(), d) })
        assertTrue(fails { Bundle.read(zip(j, *Array(TRACKS * PADS + 1) { "samples/$it.wav" to good }).inputStream(), d) })
        assertTrue(fails { Bundle.read(zip(j, "samples/../T.wav" to good).inputStream(), d) })
        assertTrue(fails { Bundle.read(zip(j, "samples/T.wav" to good, "samples/B.wav" to byteArrayOf(1)).inputStream(), d) })
        assertTrue(d.list()!!.isEmpty())
        val out = java.io.ByteArrayOutputStream()
        assertEquals(3, Bundle.copyLimited("abc".byteInputStream(), out, 3))
        assertTrue(fails { Bundle.copyLimited("abcd".byteInputStream(), out, 3) })
        d.deleteRecursively()
    }
    @Test fun aMissingSampleIsNotLeftOutSilently() { val d = dirOf("gone"); val p = Demo.make(); p.tracks[0].samples[2] = "Gone.wav"; val o = java.io.ByteArrayOutputStream(); assertTrue(fails { Bundle.write(o, p.json(), d) }); assertEquals(0, o.size()); d.deleteRecursively() }
    @Test fun importsAtTheSameTimeKeepTheirOwnFiles() {
        val d = dirOf("many"); val names = java.util.Collections.synchronizedList(ArrayList<Pair<String, Int>>()); (0 until 24).map { i -> kotlin.concurrent.thread { names.add(SampleFiles.add(d, "Hit") { it.writeText("$i") } to i) } }.forEach { it.join() }
        assertEquals(24, names.map { it.first }.toSet().size); for ((n, i) in names) assertEquals("$i", File(d, n).readText()); assertEquals(24, d.list()!!.size); d.deleteRecursively()
    }
    @Test fun stepsThroughEveryScale() { for (sc in Theory.SCALES) for (root in 0..11) for (n in 20..99) { val up = Theory.step(n, 1, root, sc); val down = Theory.step(n, -1, root, sc); assertTrue("${sc.name} $root $n", down < n && n < up); assertTrue(Theory.inScale(up, root, sc) && Theory.inScale(down, root, sc)) } }
    @Test fun everyKindOfChordHasANameAndNotes() { for (sc in Theory.SCALES) for (type in Theory.CHORDS.indices) for (d in 0..6) { val c = Chord(d, type, d % 3); val n = Theory.chord(c, 9, sc); assertTrue("${sc.name} $type $d: $n", n.size >= 2 && n.all { it in 0..127 }); assertTrue(Theory.chordName(c, 9, sc).isNotEmpty()) } }
    /** The Setup page and the download both take the version from the build, the README has to follow. */
    @Test fun theReadmeNamesThisVersion() { val v = Regex("versionName = \"(.*?)\"").find(File("build.gradle.kts").readText())!!.groupValues[1]; assertTrue("README.md does not mention $v", v in File("../README.md").readText()) }
}
