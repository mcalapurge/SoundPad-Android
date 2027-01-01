package app.soundpad

import kotlin.math.*

const val TRACKS = 8; const val MASTER = 8; const val RET_A = 9; const val RET_B = 10; const val BUSES = 11
const val SCENES = 16; const val PADS = 16; const val SLOTS = 4; const val NP = 288
const val PPQ = 96; const val STEP = 24; const val BAR = 384

/** Parameter numbers, the same as in core.h. */
object P {
    const val A = 0; const val B = 8; const val TYPE = 0; const val WT = 1; const val SHAPE = 2; const val SPREAD = 3; const val OCT = 4; const val SEMI = 5; const val FINE = 6; const val LEVEL = 7
    const val SUB = 16; const val NOISE = 17; const val FM = 18; const val RING = 19; const val F_TYPE = 20; const val CUT = 21; const val RES = 22; const val F_DRIVE = 23; const val F_ENV = 24; const val F_KEY = 25
    const val AMP_A = 26; const val AMP_D = 27; const val AMP_S = 28; const val AMP_R = 29; const val FIL_A = 30; const val FIL_D = 31; const val FIL_S = 32; const val FIL_R = 33
    const val L1 = 34; const val L2 = 39; const val MODE = 44; const val GLIDE = 45; const val WIDTH = 46; const val VEL_AMP = 47; const val VEL_FIL = 48; const val ENV_POS = 49; const val ENV_PITCH = 50; const val DRIFT = 51; const val GAIN = 52
    const val ARP_ON = 53; const val ARP_MODE = 54; const val ARP_RATE = 55; const val ARP_OCT = 56; const val ARP_GATE = 57; const val HP_CUT = 58; const val HP_RES = 59; const val T_TYPE = 63
    const val VOL = 64; const val PAN = 65; const val SEND_A = 66; const val SEND_B = 67; const val MUTE = 68; const val SOLO = 69; const val FX = 72; const val DRUM = 128
    // master only
    const val T_DRIVE = 0; const val T_BIAS = 1; const val T_WOW = 2; const val T_FLUTTER = 3; const val T_HISS = 4; const val T_AGE = 5; const val T_SPEED = 6; const val T_MIX = 7; const val T_ON = 8; const val T_STOP = 9; const val LIM_ON = 10; const val LIM_GAIN = 11
    // inside a drum pad
    const val D_MODEL = 0; const val D_TUNE = 1; const val D_DECAY = 2; const val D_TONE = 3; const val D_SNAP = 4; const val D_DRIVE = 5; const val D_LEVEL = 6; const val D_PAN = 7; const val D_FILTER = 8; const val D_CHOKE = 9
    fun fx(slot: Int, i: Int) = FX + slot * 10 + i
    fun drum(pad: Int, i: Int) = DRUM + pad * 10 + i
}

/** One adjustable value: its range, its start value and how it reads. [names] makes it a list of choices; [whole] a whole number. */
class Spec(val name: String, val def: Float, val min: Float = 0f, val max: Float = 1f, val names: List<String>? = null, val whole: Boolean = names != null, val fmt: (Float) -> String = Fmt.pct) {
    fun text(v: Float) = names?.getOrNull(v.roundToInt()) ?: fmt(v)
    fun fit(v: Float) = v.coerceIn(min, max).let { if (whole) it.roundToInt().toFloat() else it }
    val bipolar get() = min < 0
    fun norm(v: Float) = (v - min) / (max - min)
}

object Fmt {
    val pct = { v: Float -> "${(v * 100).roundToInt()}%" }
    val signed = { v: Float -> (v * 100).roundToInt().let { if (it > 0) "+$it" else "$it" } }
    fun hz(f: Float) = if (f < 1000) "${f.roundToInt()} Hz" else if (f < 10000) "%.2f k".format(f / 1000) else "%.1f k".format(f / 1000)
    fun sec(s: Float) = if (s < .01f) "%.1f ms".format(s * 1000) else if (s < 1) "${(s * 1000).roundToInt()} ms" else "%.2f s".format(s)
    fun dbText(d: Float) = if (d < -70) "-inf" else if (abs(d) < .05f) "0.0 dB" else "%+.1f dB".format(d)
    val cut = { v: Float -> hz(20 * 1000f.pow(v)) }
    val attack = { v: Float -> sec(.001f * 10000f.pow(v)) }
    val decay = { v: Float -> sec(.005f * 3000f.pow(v)) }
    val pan = { v: Float -> (v * 50).roundToInt().let { if (it == 0) "C" else if (it < 0) "${-it} L" else "$it R" } }
    val fader = { v: Float -> dbText(if (v < .01f) -99f else 20 * log10(2 * v * v * v)) }
    val send = { v: Float -> dbText(if (v < .01f) -99f else 40 * log10(v)) }
    val semi = { v: Float -> v.roundToInt().let { if (it > 0) "+$it" else "$it" } }
    val cents = { v: Float -> (v * 50).roundToInt().let { if (it > 0) "+$it ct" else "$it ct" } }
    fun range(a: Float, k: Float, f: (Float) -> String) = { v: Float -> f(a * k.pow(v)) }
    fun gain(db: Float) = { v: Float -> dbText(v * db) }
}

object Params {
    val DIVS = listOf("4 bars", "2 bars", "1 bar", "1/2", "1/4 .", "1/4", "1/8 .", "1/8", "1/8 T", "1/16", "1/16 T", "1/32")
    val FILTERS = listOf("LP 12", "LP 24", "HP 12", "HP 24", "Band", "Notch", "Ladder 24", "JP LP 12", "JP LP 24", "JP Band", "JP HP 24", "Acid 303")
    val TABLES = listOf("Basic Morph", "Pulse Width", "Harmonics", "Vowels", "Bell", "FM Soft", "FM Hard", "Sync", "Organ", "Glass", "Stepped", "Growl", "Choir", "Metal", "Folder", "Spectra")
    val OSCS = listOf("Saw", "Square", "Triangle", "Sine", "Super Saw", "Wavetable")
    val LFOS = listOf("Sine", "Triangle", "Ramp dn", "Ramp up", "Square", "Random", "Drift")
    val DESTS = listOf("Off", "Pitch", "Cutoff", "Shape A", "Shape B", "Level", "Pan", "Resonance", "FM")
    val MODELS = listOf("Kick 808", "Kick 909", "Kick Hard", "Snare 808", "Snare 909", "Clap", "Hat Closed", "Hat Open", "Rim", "Tom", "Conga", "Cowbell", "Clave", "Crash", "Ride", "Shaker", "Zap", "Sample")
    val FX = listOf("Empty", "EQ", "Compressor", "Drive", "Crusher", "Chorus", "Flanger", "Phaser", "Delay", "Tape Echo", "Reverb", "Tape", "Filter", "Pump", "Tremolo", "Width")
    val SPEEDS = listOf("7.5 ips", "15 ips", "30 ips")
    private val ONOFF = listOf("Off", "On")
    const val SAMPLE = 17; const val SUPER = 4; const val TABLE = 5

    private val synth = HashMap<Int, Spec>().apply {
        for (o in listOf(P.A, P.B)) { val a = o == P.A
            put(o, Spec("Wave", 0f, 0f, 5f, OSCS)); put(o + 1, Spec("Table", 0f, 0f, 15f, TABLES)); put(o + 2, Spec("Shape", 0f)); put(o + 3, Spec("Spread", 0f)); put(o + 4, Spec("Octave", 0f, -3f, 3f, whole = true, fmt = Fmt.semi)); put(o + 5, Spec("Semi", 0f, -12f, 12f, whole = true, fmt = Fmt.semi)); put(o + 6, Spec("Fine", 0f, -1f, 1f, fmt = Fmt.cents)); put(o + 7, Spec("Level", if (a) .8f else 0f)) }
        put(P.SUB, Spec("Sub", 0f)); put(P.NOISE, Spec("Noise", 0f)); put(P.FM, Spec("FM B>A", 0f)); put(P.RING, Spec("Ring", 0f))
        put(P.F_TYPE, Spec("Filter", 1f, 0f, 11f, FILTERS)); put(P.CUT, Spec("Cutoff", .8f, fmt = Fmt.cut)); put(P.RES, Spec("Reso", .15f)); put(P.F_DRIVE, Spec("Drive", 0f)); put(P.F_ENV, Spec("Env", 0f, -1f, 1f, fmt = Fmt.signed)); put(P.F_KEY, Spec("Key", .3f))
        put(P.AMP_A, Spec("Attack", .05f, fmt = Fmt.attack)); put(P.AMP_D, Spec("Decay", .5f, fmt = Fmt.decay)); put(P.AMP_S, Spec("Sustain", .8f)); put(P.AMP_R, Spec("Release", .4f, fmt = Fmt.decay))
        put(P.FIL_A, Spec("Attack", 0f, fmt = Fmt.attack)); put(P.FIL_D, Spec("Decay", .5f, fmt = Fmt.decay)); put(P.FIL_S, Spec("Sustain", .2f)); put(P.FIL_R, Spec("Release", .4f, fmt = Fmt.decay))
        for (l in listOf(P.L1, P.L2)) { put(l, Spec("Wave", 0f, 0f, 6f, LFOS)); put(l + 1, Spec("Rate", .5f)); put(l + 2, Spec("Sync", 0f, 0f, 1f, ONOFF)); put(l + 3, Spec("Depth", 0f)); put(l + 4, Spec("Target", if (l == P.L1) 2f else 1f, 0f, 8f, DESTS)) }
        put(P.MODE, Spec("Voices", 0f, 0f, 2f, listOf("Poly", "Mono", "Legato"))); put(P.GLIDE, Spec("Glide", 0f)); put(P.WIDTH, Spec("Stereo", .6f)); put(P.VEL_AMP, Spec("Vel>Amp", .5f)); put(P.VEL_FIL, Spec("Vel>Filt", .2f)); put(P.ENV_POS, Spec("Env>Shape", 0f, -1f, 1f, fmt = Fmt.signed)); put(P.ENV_PITCH, Spec("Env>Pitch", 0f, -1f, 1f, fmt = Fmt.signed)); put(P.DRIFT, Spec("Drift", .15f)); put(P.GAIN, Spec("Gain", .5f))
        put(P.ARP_ON, Spec("Arp", 0f, 0f, 1f, ONOFF)); put(P.ARP_MODE, Spec("Order", 0f, 0f, 5f, listOf("Up", "Down", "Up-Down", "Random", "As played", "Chord"))); put(P.ARP_RATE, Spec("Rate", 9f, 0f, 11f, DIVS)); put(P.ARP_OCT, Spec("Octaves", 1f, 1f, 4f, whole = true, fmt = { "${it.roundToInt()}" })); put(P.ARP_GATE, Spec("Gate", .5f))
        put(P.HP_CUT, Spec("HP Cut", 0f, fmt = { if (it < .003f) "Off" else Fmt.cut(it * .85f) })); put(P.HP_RES, Spec("HP Reso", 0f)); put(P.T_TYPE, Spec("Type", 0f, 0f, 1f, listOf("Synth", "Drums")))
    }
    private val mix = mapOf(P.VOL to Spec("Volume", .794f, fmt = Fmt.fader), P.PAN to Spec("Pan", 0f, -1f, 1f, fmt = Fmt.pan), P.SEND_A to Spec("Send A", 0f, fmt = Fmt.send), P.SEND_B to Spec("Send B", 0f, fmt = Fmt.send), P.MUTE to Spec("Mute", 0f, 0f, 1f, ONOFF), P.SOLO to Spec("Solo", 0f, 0f, 1f, ONOFF))
    private val tape = listOf(Spec("Drive", .35f), Spec("Bias", .5f), Spec("Wow", .15f), Spec("Flutter", .12f), Spec("Hiss", .1f), Spec("Age", .2f), Spec("Speed", 1f, 0f, 2f, SPEEDS), Spec("Mix", 1f))
    private val master = tape + listOf(Spec("Tape", 0f, 0f, 1f, ONOFF), Spec("Stop time", .4f, fmt = { Fmt.sec(.15f + it * it * 2.2f) }), Spec("Limiter", 1f, 0f, 1f, ONOFF), Spec("Lim Gain", 0f, fmt = Fmt.gain(18f)))
    private val drum = listOf(Spec("Sound", 0f, 0f, 17f, MODELS), Spec("Tune", 0f, -1f, 1f, fmt = { if (abs(it) < .004f) "0 st" else "%+.1f st".format(it * 12) }), Spec("Decay", .4f), Spec("Tone", .5f), Spec("Snap", .5f), Spec("Drive", 0f), Spec("Level", .8f), Spec("Pan", 0f, -1f, 1f, fmt = Fmt.pan), Spec("Filter", 0f, -1f, 1f, fmt = { if (abs(it) < .011f) "Off" else if (it < 0) "LP ${Fmt.cut(1 + it * .8f)}" else "HP ${Fmt.cut(it * .8f)}" }), Spec("Choke", 0f, 0f, 4f, listOf("Off", "1", "2", "3", "4")))
    private val smpTune = Spec("Pitch", 0f, -1f, 1f, fmt = { if (abs(it) < .002f) "0 st" else "%+.1f st".format(it * 24) }); private val smpStart = Spec("Start", 0f); private val smpAttack = Spec("Attack", 0f); private val smpDecay = Spec("Decay", 1f, fmt = { if (it > .99f) "Full" else Fmt.sec((.01f + it * it * 3) * 2) })
    private fun rate(d: Float) = Spec("Rate", d, 0f, 11f, DIVS); private fun time(d: Float) = Spec("Time", d, 0f, 11f, DIVS)
    val fx: List<List<Spec>> = listOf(
        emptyList(),
        listOf(Spec("Low", 0f, -1f, 1f, fmt = Fmt.gain(18f)), Spec("Low Hz", .4f, fmt = Fmt.range(30f, 20f, Fmt::hz)), Spec("Mid", 0f, -1f, 1f, fmt = Fmt.gain(18f)), Spec("Mid Hz", .5f, fmt = Fmt.range(150f, 50f, Fmt::hz)), Spec("Mid Q", .25f), Spec("High", 0f, -1f, 1f, fmt = Fmt.gain(18f)), Spec("High Hz", .6f, fmt = Fmt.range(1500f, 9f, Fmt::hz)), Spec("Out", 0f, -1f, 1f, fmt = Fmt.gain(18f))),
        listOf(Spec("Thresh", .35f, fmt = Fmt.gain(-48f)), Spec("Ratio", .4f, fmt = { "%.1f:1".format(1 + it * it * 19) }), Spec("Attack", .25f, fmt = { Fmt.sec(.0002f + it * it * .1f) }), Spec("Release", .3f, fmt = { Fmt.sec(.02f + it * it) }), Spec("Makeup", .15f, fmt = Fmt.gain(24f)), Spec("Mix", 1f)),
        listOf(Spec("Type", 0f, 0f, 4f, listOf("Soft", "Tube", "Hard", "Fold", "Fuzz")), Spec("Drive", .35f), Spec("Tone", .7f, fmt = Fmt.range(600f, 30f, Fmt::hz)), Spec("Output", .7f), Spec("Mix", 1f)),
        listOf(Spec("Bits", .5f, fmt = { "%.1f".format(1 + (1 - it) * 14) }), Spec("Rate", .3f, fmt = { Fmt.hz(48000 / (1 + it * it * 60)) }), Spec("Jitter", 0f), Spec("Tone", .8f, fmt = Fmt.range(800f, 25f, Fmt::hz)), Spec("Mix", 1f)),
        listOf(Spec("Rate", .35f, fmt = { "%.2f Hz".format(.1f * 100f.pow(it)) }), Spec("Depth", .4f), Spec("Feedback", 0f), Spec("Delay", .3f), Spec("Mix", .5f)),
        listOf(Spec("Rate", .3f, fmt = { "%.2f Hz".format(.03f * 100f.pow(it)) }), Spec("Depth", .5f), Spec("Feedback", .5f), Spec("Delay", .2f), Spec("Mix", .7f)),
        listOf(Spec("Rate", .3f, fmt = { "%.2f Hz".format(.05f * 600f.pow(it * .7f)) }), Spec("Depth", .6f), Spec("Feedback", .5f), Spec("Centre", .45f), Spec("Stages", 1f, 0f, 4f, listOf("4", "6", "8", "10", "12")), Spec("Mix", .8f)),
        listOf(time(6f), Spec("Feedback", .45f), Spec("Tone", .6f, fmt = Fmt.range(500f, 36f, Fmt::hz)), Spec("Low cut", .4f, fmt = Fmt.range(20f, 60f, Fmt::hz)), Spec("Ping-pong", 1f, 0f, 1f, ONOFF), Spec("Mod", .1f), Spec("Mix", .25f)),
        listOf(time(6f), Spec("Feedback", .5f), Spec("Wobble", .3f), Spec("Drive", .35f), Spec("Tone", .45f, fmt = Fmt.range(900f, 12f, Fmt::hz)), Spec("Spread", .3f), Spec("Mix", .25f)),
        listOf(Spec("Size", .55f), Spec("Decay", .5f, fmt = { Fmt.sec(.25f * 60f.pow(it)) }), Spec("Damping", .4f), Spec("Pre-delay", .25f, fmt = { Fmt.sec(it * it * .25f) }), Spec("Low cut", .45f, fmt = Fmt.range(20f, 40f, Fmt::hz)), Spec("Width", .8f), Spec("Mix", .25f)),
        tape,
        listOf(Spec("Type", 6f, 0f, 11f, FILTERS), Spec("Cutoff", .6f, fmt = Fmt.cut), Spec("Reso", .3f), Spec("Drive", .1f), rate(2f), Spec("LFO", 0f, -1f, 1f, fmt = Fmt.signed), Spec("Env", 0f, -1f, 1f, fmt = Fmt.signed), Spec("Mix", 1f)),
        listOf(Spec("Amount", .7f), rate(5f), Spec("Length", .6f), Spec("Curve", .3f)),
        listOf(rate(7f), Spec("Depth", .6f), Spec("Square", 0f), Spec("Stereo", 0f)),
        listOf(Spec("Width", .5f, fmt = { "${(it * 200).roundToInt()}%" }), Spec("Bass mono", .3f), Spec("Haas", 0f)))

    private val lfoFree = Spec("Rate", .5f, fmt = { "%.2f Hz".format(.05f * 600f.pow(it)) }); private val lfoSync = Spec("Rate", .5f, fmt = { DIVS[(it * 11).roundToInt().coerceIn(0, 11)] })
    private val none = Spec("-", 0f)
    /** The description of parameter [id] on bus [b]; what a slot or pad holds decides the meaning of its values ([v] = current values). */
    fun spec(b: Int, id: Int, v: FloatArray): Spec = when {
        id >= P.DRUM -> { val i = (id - P.DRUM) % 10; if (v[id - i].roundToInt() == SAMPLE) when (i) { 1 -> smpTune; 2 -> smpDecay; 3 -> smpStart; 4 -> smpAttack; else -> drum[i] } else drum[i] }
        id >= P.FX -> if (id >= P.FX + SLOTS * 10) none else when (val i = (id - P.FX) % 10) { 0 -> fxType; 1 -> fxOn; else -> fx[v[id - i].roundToInt().coerceIn(0, fx.size - 1)].getOrNull(i - 2) ?: none }
        id >= 64 -> mix[id] ?: none
        b == MASTER -> master.getOrNull(id) ?: none
        b < TRACKS && (id == P.L1 + 1 || id == P.L2 + 1) -> if (v[id + 1] > .5f) lfoSync else lfoFree
        b < TRACKS -> synth[id] ?: none
        else -> none
    }
    private val fxType = Spec("Effect", 0f, 0f, 15f, FX); private val fxOn = Spec("On", 1f, 0f, 1f, ONOFF)
    /** A readable name such as "Osc A Level", for automation lanes. */
    fun title(b: Int, id: Int, v: FloatArray): String { val s = spec(b, id, v).name; return when { id >= P.DRUM -> "Pad ${(id - P.DRUM) / 10 + 1} $s"; id >= P.FX -> "${FX[v[id - (id - P.FX) % 10].roundToInt().coerceIn(0, 15)]} $s"; id >= 64 -> s; id < 8 -> "Osc A $s"; id < 16 -> "Osc B $s"; id in 26..29 -> "Amp $s"; id in 30..33 -> "Filter $s"; id in 34..38 -> "LFO 1 $s"; id in 39..43 -> "LFO 2 $s"; else -> s } }
    /** Labels that change with the chosen wave. */
    fun oscName(wave: Int, i: Int) = when { i == P.SHAPE && wave == SUPER -> "Detune"; i == P.SHAPE && wave == TABLE -> "Position"; i == P.SHAPE && wave == 1 -> "Width"; i == P.SPREAD && wave == SUPER -> "Mix"; i == P.SPREAD -> "Unison"; else -> null }

    fun defaults(b: Int): FloatArray { val v = FloatArray(NP); for (pad in 0 until PADS) v[P.drum(pad, 0)] = KIT[pad].first.toFloat(); for (i in 0 until NP) { if (i >= P.DRUM && (i - P.DRUM) % 10 == 0) continue; v[i] = spec(b, i, v).def }; for (s in 0 until SLOTS) v[P.fx(s, 1)] = 1f
        for (pad in 0 until PADS) { v[P.drum(pad, 1)] = KIT[pad].second; if (KIT[pad].first in 6..7) v[P.drum(pad, 9)] = 1f }
        if (b == RET_A) load(v, 0, 10).also { v[P.fx(0, 8)] = 1f }; if (b == RET_B) load(v, 0, 8).also { v[P.fx(0, 8)] = 1f }; return v }
    /** Puts effect [type] in a slot with its start values. */
    fun load(v: FloatArray, slot: Int, type: Int) { v[P.fx(slot, 0)] = type.toFloat(); v[P.fx(slot, 1)] = 1f; for (i in 0 until 8) v[P.fx(slot, 2 + i)] = fx[type].getOrNull(i)?.def ?: 0f }
    /** The standard kit: model and tuning of each pad. */
    val KIT = listOf(0 to 0f, 3 to 0f, 6 to 0f, 7 to 0f, 1 to 0f, 4 to 0f, 5 to 0f, 8 to 0f, 9 to -.3f, 9 to .1f, 9 to .5f, 10 to 0f, 11 to 0f, 15 to 0f, 14 to 0f, 13 to 0f)
}
