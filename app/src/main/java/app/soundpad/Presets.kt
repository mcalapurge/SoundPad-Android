package app.soundpad

/** A sound: [v] lists parameters that differ from the start values, as number to value. */
class Preset(val name: String, val group: String, vararg val v: Pair<Int, Float>)

object Presets {
    private const val A = P.A; private const val B = P.B
    private fun amp(a: Float, d: Float, s: Float, r: Float) = arrayOf(P.AMP_A to a, P.AMP_D to d, P.AMP_S to s, P.AMP_R to r)
    private fun fil(type: Int, cut: Float, res: Float, env: Float, d: Float = .5f, s: Float = .2f, a: Float = 0f, drive: Float = 0f) = arrayOf(P.F_TYPE to type.toFloat(), P.CUT to cut, P.RES to res, P.F_ENV to env, P.FIL_D to d, P.FIL_S to s, P.FIL_A to a, P.F_DRIVE to drive)
    private fun osc(o: Int, type: Int, shape: Float = 0f, spread: Float = 0f, level: Float = .8f, oct: Int = 0, semi: Int = 0, fine: Float = 0f, table: Int = 0) = arrayOf(o to type.toFloat(), o + 1 to table.toFloat(), o + 2 to shape, o + 3 to spread, o + 4 to oct.toFloat(), o + 5 to semi.toFloat(), o + 6 to fine, o + 7 to level)
    private fun lfo(n: Int, shape: Int, rate: Float, depth: Float, dest: Int, sync: Boolean = false) = (if (n == 1) P.L1 else P.L2).let { arrayOf(it to shape.toFloat(), it + 1 to rate, it + 2 to if (sync) 1f else 0f, it + 3 to depth, it + 4 to dest.toFloat()) }
    val SYNTH = listOf(
        Preset("Acid Saw", "Bass", *osc(A, 0), *fil(11, .28f, .78f, .55f, .42f, 0f, drive = .25f), *amp(0f, .6f, .7f, .15f), P.MODE to 2f, P.GLIDE to .32f, P.VEL_FIL to .7f, P.VEL_AMP to .4f, P.DRIFT to .05f),
        Preset("Acid Square", "Bass", *osc(A, 1), *fil(11, .24f, .85f, .6f, .38f, 0f, drive = .35f), *amp(0f, .6f, .7f, .15f), P.MODE to 2f, P.GLIDE to .32f, P.VEL_FIL to .8f, P.VEL_AMP to .4f),
        Preset("Ladder Bass", "Bass", *osc(A, 0, level = .75f), *osc(B, 1, .1f, level = .6f, oct = -1, fine = .12f), *fil(6, .3f, .35f, .4f, .42f, .1f, drive = .3f), *amp(0f, .55f, .6f, .2f), P.MODE to 1f, P.SUB to .5f),
        Preset("Sub Deep", "Bass", *osc(A, 3, .15f, level = .85f), *fil(1, .55f, 0f, 0f), *amp(.05f, .6f, .9f, .25f), P.MODE to 2f, P.GLIDE to .25f, P.SUB to .5f, P.GAIN to .55f),
        Preset("Reese", "Bass", *osc(A, 0, spread = .55f, level = .7f), *osc(B, 0, spread = .7f, level = .6f, fine = .25f), *fil(6, .42f, .2f, .1f, drive = .45f), *amp(.05f, .5f, .9f, .25f), *lfo(1, 0, .18f, .15f, 2), P.MODE to 1f, P.SUB to .55f, P.WIDTH to .5f),
        Preset("Growl Table", "Bass", *osc(A, 5, .2f, table = 11), *osc(B, 1, level = .4f, oct = -1), *fil(6, .6f, .3f, .2f, drive = .4f), *amp(0f, .5f, .8f, .2f), *lfo(1, 0, .636f, .7f, 3, true), P.MODE to 1f),
        Preset("JP Super Lead", "Lead", *osc(A, 4, .42f, .75f), *osc(B, 0, level = .35f, oct = 1), *fil(8, .78f, .2f, .15f), *amp(0f, .6f, .85f, .4f), P.HP_CUT to .28f, P.MODE to 2f, P.GLIDE to .3f, P.WIDTH to .9f),
        Preset("Hoover", "Lead", *osc(A, 4, .55f, .8f), *osc(B, 1, .3f, .4f, .6f, -1), *fil(8, .68f, .35f, .2f), *amp(.1f, .6f, .9f, .4f), P.ENV_PITCH to -.28f, P.FIL_D to .4f, P.WIDTH to .8f, P.MODE to 2f, P.GLIDE to .4f),
        Preset("Sync Lead", "Lead", *osc(A, 5, .5f, .2f, table = 7), *fil(1, .85f, .2f, 0f), *amp(0f, .6f, .8f, .35f), P.ENV_POS to .45f, P.FIL_D to .55f, P.MODE to 1f, *lfo(2, 0, .74f, .12f, 1)),
        Preset("Soft Square", "Lead", *osc(A, 1, .05f), *osc(B, 2, level = .5f, oct = 1), *fil(0, .6f, .15f, .15f), *amp(.15f, .6f, .8f, .35f), *lfo(2, 0, .72f, .14f, 1), P.MODE to 2f, P.GLIDE to .3f),
        Preset("Super Saw Pad", "Pad", *osc(A, 4, .38f, .8f), *osc(B, 4, .5f, .6f, .55f, 1), *fil(8, .6f, .15f, .15f, .7f, .5f, .6f), *amp(.62f, .7f, .85f, .72f), P.HP_CUT to .25f, P.WIDTH to 1f, *lfo(1, 0, .12f, .12f, 2)),
        Preset("Glass Drift", "Pad", *osc(A, 5, .3f, .35f, table = 9), *osc(B, 5, .5f, .3f, .5f, 1, table = 12), *fil(0, .7f, .1f, .1f), *amp(.65f, .7f, .8f, .75f), *lfo(1, 6, .3f, .6f, 3), P.WIDTH to 1f),
        Preset("Vowel Choir", "Pad", *osc(A, 5, .1f, .45f, table = 3), *osc(B, 5, .4f, .5f, .6f, table = 12), *fil(1, .72f, .1f, 0f), *amp(.58f, .7f, .9f, .68f), *lfo(1, 0, .1f, .8f, 3), P.WIDTH to .9f),
        Preset("Warm Analog", "Pad", *osc(A, 0, spread = .4f, level = .7f), *osc(B, 1, .3f, .3f, .55f, fine = -.15f), *fil(6, .5f, .15f, .2f, .75f, .5f, .6f), *amp(.6f, .7f, .8f, .7f), P.WIDTH to .8f, P.DRIFT to .4f),
        Preset("Trance Pluck", "Pluck", *osc(A, 4, .35f, .7f), *osc(B, 0, level = .4f, oct = 1), *fil(8, .35f, .25f, .6f, .36f, 0f), *amp(0f, .48f, .1f, .38f), P.HP_CUT to .25f, P.WIDTH to .9f),
        Preset("Table Pluck", "Pluck", *osc(A, 5, .55f, .2f, table = 5), *fil(1, .42f, .2f, .5f, .38f, 0f), *amp(0f, .5f, 0f, .45f), P.ENV_POS to .3f, P.VEL_FIL to .5f),
        Preset("FM Bell", "Pluck", *osc(A, 3), *osc(B, 3, level = 0f, oct = 1, semi = 7), *fil(0, .95f, 0f, 0f), *amp(0f, .68f, 0f, .65f), P.FM to .5f, P.VEL_AMP to .6f),
        Preset("House Organ", "Keys", *osc(A, 5, .45f, table = 8), *osc(B, 3, level = .5f, oct = -1), *fil(0, .7f, .1f, .15f, .3f, 0f), *amp(0f, .5f, .75f, .15f)),
        Preset("Tape Keys", "Keys", *osc(A, 2), *osc(B, 5, .25f, 0f, .45f, 1, table = 5), *fil(0, .55f, .1f, .25f, .5f, .1f), *amp(.02f, .66f, .35f, .4f), *lfo(2, 6, .6f, .2f, 1), P.DRIFT to .6f, P.VEL_FIL to .5f),
        Preset("Chord Stab", "Keys", *osc(A, 0, spread = .3f), *osc(B, 1, level = .5f, oct = -1), *fil(6, .38f, .3f, .5f, .35f, .05f, drive = .2f), *amp(0f, .42f, .15f, .25f)),
        Preset("Pulse Strings", "Keys", *osc(A, 1, .2f, .4f), *osc(B, 0, level = .5f, oct = 1), *fil(7, .62f, .1f, 0f), *amp(.48f, .6f, .9f, .55f), *lfo(1, 1, .4f, .4f, 3), P.HP_CUT to .3f, P.WIDTH to .9f),
        Preset("Noise Riser", "FX", *osc(A, 4, .6f, .7f, .3f), *fil(4, .3f, .6f, .6f, .5f, 1f, .85f), *amp(.7f, .6f, 1f, .6f), P.NOISE to .9f, P.ENV_PITCH to .5f),
        Preset("Metal Hit", "FX", *osc(A, 5, .7f, .2f, table = 13), *osc(B, 3, level = .3f, semi = 6, oct = 1), *fil(9, .6f, .5f, .3f), *amp(0f, .6f, 0f, .6f), P.RING to .6f),
        Preset("Init", "FX"))
    /** Kits set the model and character of all 16 pads: model, tune, decay, tone, snap, drive, level. */
    private fun kit(name: String, vararg r: List<Number>) = Preset(name, "Kit", *r.flatMapIndexed { pad, x -> x.mapIndexed { i, q -> P.drum(pad, i) to q.toFloat() } + (P.drum(pad, 9) to if (x[0] == 6 || x[0] == 7) 1f else 0f) }.toTypedArray())
    val KITS = listOf(
        kit("808 Classic", listOf(0, 0, .6, .4, .3, .1, .9), listOf(3, 0, .4, .5, .5, 0, .8), listOf(6, 0, .3, .5, .4, 0, .62), listOf(7, 0, .5, .5, .4, 0, .6), listOf(0, .2, .3, .6, .6, .2, .85), listOf(3, .2, .3, .7, .8, .1, .75), listOf(5, 0, .45, .5, .4, 0, .78), listOf(8, 0, .4, .5, .4, 0, .7), listOf(9, -.4, .5, .5, .2, 0, .8), listOf(9, 0, .5, .5, .2, 0, .8), listOf(9, .4, .45, .5, .2, 0, .8), listOf(10, .2, .4, .5, .3, 0, .75), listOf(11, 0, .4, .5, .4, 0, .62), listOf(15, 0, .25, .5, .3, 0, .6), listOf(14, 0, .5, .5, .4, 0, .55), listOf(13, 0, .5, .5, .5, 0, .65)),
        kit("909 Club", listOf(1, 0, .5, .5, .6, .15, .92), listOf(4, 0, .4, .5, .6, .1, .8), listOf(6, .1, .3, .6, .6, .1, .62), listOf(7, .1, .5, .6, .6, .1, .6), listOf(1, -.15, .35, .7, .9, .3, .88), listOf(4, .25, .3, .7, .8, .2, .75), listOf(5, .05, .5, .6, .5, .1, .8), listOf(8, .1, .4, .6, .6, .1, .7), listOf(9, -.3, .45, .7, .5, .1, .8), listOf(9, .05, .45, .7, .5, .1, .8), listOf(9, .4, .4, .7, .5, .1, .8), listOf(10, .3, .35, .5, .4, 0, .72), listOf(11, .1, .35, .6, .5, .1, .6), listOf(15, .1, .25, .6, .4, 0, .6), listOf(14, .1, .55, .6, .5, 0, .58), listOf(13, .1, .6, .6, .6, 0, .66)),
        kit("Warehouse", listOf(2, -.05, .55, .5, .7, .45, .9), listOf(4, -.2, .3, .4, .9, .4, .72), listOf(6, -.1, .2, .7, .8, .35, .6), listOf(7, -.2, .35, .6, .7, .3, .56), listOf(2, -.3, .8, .3, .2, .6, .8), listOf(5, -.3, .35, .4, .8, .3, .7), listOf(5, 0, .6, .5, .3, .2, .76), listOf(8, -.3, .6, .7, .7, .4, .7), listOf(9, -.6, .6, .8, .4, .4, .78), listOf(9, -.2, .5, .8, .4, .4, .78), listOf(16, 0, .3, .2, .3, .3, .6), listOf(10, -.3, .4, .7, .5, .3, .7), listOf(12, 0, .4, .5, .4, .3, .6), listOf(15, -.2, .2, .7, .5, .3, .6), listOf(14, -.3, .6, .4, .3, .3, .56), listOf(13, -.3, .7, .4, .5, .3, .62)),
        kit("Trap Night", listOf(0, -.1, .95, .5, .5, .35, .95), listOf(3, .2, .3, .8, .9, .1, .8), listOf(6, .3, .15, .8, .6, 0, .6), listOf(7, .3, .4, .8, .5, 0, .58), listOf(1, 0, .3, .5, .9, .3, .88), listOf(4, .4, .25, .9, .9, .2, .75), listOf(5, .2, .4, .7, .6, .1, .84), listOf(8, .3, .3, .8, .7, 0, .74), listOf(0, -.3, .9, .3, .1, .5, .85), listOf(9, .2, .6, .4, .2, 0, .78), listOf(9, .6, .5, .4, .2, 0, .78), listOf(12, 0, .5, .4, .3, 0, .62), listOf(11, .3, .25, .7, .5, 0, .58), listOf(15, .2, .15, .8, .6, 0, .6), listOf(16, .2, .4, .5, .6, .1, .6), listOf(13, .2, .8, .7, .5, 0, .64)),
        kit("Dusty Tape", listOf(1, -.15, .35, .3, .3, .4, .88), listOf(4, -.25, .35, .2, .5, .35, .78), listOf(6, -.3, .25, .2, .3, .3, .6), listOf(7, -.3, .35, .2, .3, .3, .55), listOf(0, -.1, .4, .3, .2, .5, .85), listOf(8, -.4, .7, .3, .6, .3, .74), listOf(5, -.3, .35, .2, .6, .3, .74), listOf(8, -.2, .4, .3, .4, .3, .7), listOf(9, -.5, .4, .3, .2, .3, .78), listOf(9, -.1, .4, .3, .2, .3, .78), listOf(9, .3, .35, .3, .2, .3, .78), listOf(10, 0, .3, .3, .4, .3, .72), listOf(11, -.3, .3, .2, .3, .3, .55), listOf(15, -.4, .3, .2, .2, .2, .6), listOf(14, -.4, .4, .2, .2, .2, .55), listOf(13, -.4, .5, .2, .3, .3, .6)))
    fun apply(t: Track, x: Preset) {
        val kit = x.group == "Kit"; val d = Params.defaults(0)
        if (kit) { t.v[P.T_TYPE] = 1f; for (i in P.DRUM until NP) t.v[i] = d[i] } else { t.v[P.T_TYPE] = 0f; for (i in 0 until 63) if (i !in P.ARP_ON..P.ARP_GATE) t.v[i] = d[i] }
        for ((k, v) in x.v) t.v[k] = Params.spec(0, k, t.v).fit(v); t.preset = x.name
    }
}

/** What a new player hears first, and the empty start. */
object Demo {
    private fun track(p: Project, i: Int, name: String, preset: String, vol: Float, pan: Float = 0f, a: Float = 0f, b: Float = 0f) = p.tracks[i].also { t -> t.name = name; Presets.apply(t, (Presets.SYNTH + Presets.KITS).first { it.name == preset }); t.v[P.VOL] = vol; t.v[P.PAN] = pan; t.v[P.SEND_A] = a; t.v[P.SEND_B] = b }
    private fun fx(v: FloatArray, slot: Int, type: Int, vararg x: Pair<Int, Float>) { Params.load(v, slot, type); for ((i, q) in x) v[P.fx(slot, 2 + i)] = q }
    fun blank(): Project { val p = Project(); track(p, 0, "Drums", "909 Club", .794f); track(p, 1, "Perc", "808 Classic", .7f); track(p, 2, "Bass", "Ladder Bass", .75f); track(p, 3, "Chords", "Super Saw Pad", .66f, a = .5f); track(p, 4, "Lead", "JP Super Lead", .66f, b = .4f); track(p, 5, "Pluck", "Table Pluck", .66f, b = .5f); track(p, 6, "Pad", "Glass Drift", .62f, a = .6f); track(p, 7, "FX", "Noise Riser", .6f, a = .5f); p.tracks[2].octave = 2; return p }
    fun make(): Project {
        val p = Project(); p.name = "First Light"; p.bpm = 126f; p.root = 9; p.scale = 0; val s = p.sc; val ch = listOf(Chord(0), Chord(5), Chord(2), Chord(6)); p.chords = ch
        val drums = track(p, 0, "Drums", "909 Club", .66f, a = .12f); val perc = track(p, 1, "Perc", "808 Classic", .68f, a = .3f, b = .2f); val acid = track(p, 2, "Acid", "Acid Saw", .68f, b = .3f); val pad = track(p, 3, "Supersaw", "Super Saw Pad", .68f, a = .5f)
        val lead = track(p, 4, "Lead", "JP Super Lead", .62f, a = .4f, b = .5f); val pluck = track(p, 5, "Pluck", "Table Pluck", .68f, .15f, .35f, .5f); val sub = track(p, 6, "Sub", "Sub Deep", .54f); val choir = track(p, 7, "Choir", "Vowel Choir", .6f, a = .6f)
        acid.octave = 2; sub.octave = 1
        fx(drums.v, 0, 2, 0 to .3f, 4 to .1f); fx(acid.v, 0, 3, 0 to 1f, 1 to .3f, 3 to .66f); fx(pad.v, 0, 13, 0 to .75f); fx(pad.v, 1, 5); fx(choir.v, 0, 13, 0 to .5f); fx(pluck.v, 0, 9, 0 to 6f); fx(sub.v, 0, 13, 0 to .8f, 2 to .45f); fx(lead.v, 0, 5, 4 to .35f)
        p.buses[0][P.T_ON] = 1f; p.buses[0][P.LIM_GAIN] = 0f
        fun clip(t: Track, slot: Int, bars: Int, n: List<Note>) { t.clips[slot] = Clip(bars * BAR, ArrayList(n.map { it.copy() })) }
        clip(drums, 0, 1, Theory.drums(0, 1, .2f, 3)); clip(drums, 1, 2, Theory.drums(0, 2, .6f, 5)); clip(drums, 2, 1, (0 until 4).map { Note(it * PPQ, 12, 0, 108) }); clip(drums, 3, 2, Theory.drums(1, 2, .7f, 8))
        clip(perc, 1, 2, Theory.drums(6, 2, .6f, 11).filter { it.pitch !in listOf(0, 1) }); clip(perc, 3, 2, Theory.drums(9, 2, .5f, 4).filter { it.pitch != 0 })
        clip(acid, 0, 2, Theory.bass(listOf(Chord(0)), 2, 4, 1, p.root, s, 21)); clip(acid, 1, 4, Theory.bass(ch, 4, 4, 1, p.root, s, 21)); clip(acid, 3, 4, Theory.bass(ch, 4, 4, 1, p.root, s, 34)); acid.clips[1]!!.lanes[P.CUT] = FloatArray(64) { .2f + .32f * it / 63 }; acid.clips[3]!!.lanes[P.CUT] = FloatArray(64) { .34f + .16f * kotlin.math.sin(it / 64f * 6.2832f) }
        clip(pad, 1, 4, Theory.chordNotes(ch, 0, p.root, s, 3, false)); clip(pad, 2, 4, Theory.chordNotes(ch, 0, p.root, s, 3, true)); clip(pad, 3, 4, Theory.chordNotes(ch, 5, p.root, s, 3, false)); pad.clips[2]!!.lanes[P.CUT] = FloatArray(64) { .4f + .35f * it / 63 }
        clip(pluck, 1, 4, Theory.melody(ch, 4, .75f, .35f, .8f, 4, p.root, s, 7)); clip(pluck, 2, 4, Theory.melody(ch, 4, .5f, .3f, .8f, 4, p.root, s, 7)); clip(lead, 3, 4, Theory.melody(ch, 4, .45f, .4f, .75f, 4, p.root, s, 15)); clip(sub, 1, 4, Theory.bass(ch, 4, 2, 1, p.root, s, 1)); clip(sub, 3, 4, Theory.bass(ch, 4, 3, 1, p.root, s, 1)); clip(choir, 2, 4, Theory.chordNotes(ch, 0, p.root, s, 4, false))
        var bar = 0; for ((scene, bars) in listOf(0 to 4, 1 to 8, 2 to 4, 3 to 8)) { for (t in p.tracks) if (t.clips[scene] != null) t.blocks.add(Block(bar, bars, scene)); bar += bars }; p.loopB = 4; return p
    }
}
