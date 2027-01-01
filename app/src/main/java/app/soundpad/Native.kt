package app.soundpad

/** The C++ engine. [Studio] is the only class that calls it, always from the main thread (exports use an engine of their own). */
object Native {
    init { System.loadLibrary("soundpad") }
    const val NOTE_ON = 0; const val NOTE_OFF = 1; const val PLAY = 2; const val STOP = 3; const val LAUNCH = 4; const val PANIC = 5; const val SEEK = 6; const val FREE = 7
    external fun create(): Long
    external fun destroy(h: Long)
    external fun start(h: Long): Boolean
    external fun stop()
    external fun lost(): Boolean
    external fun set(h: Long, bus: Int, id: Int, v: Float, hand: Boolean)
    external fun setAll(h: Long, bus: Int, v: FloatArray)
    external fun cmd(h: Long, type: Int, track: Int, a: Int, v: Float)
    external fun flags(h: Long, bpm: Float, swing: Float, song: Boolean, metro: Boolean, rec: Boolean, quant: Int)
    external fun tapeStop(h: Long, on: Boolean)
    external fun stem(h: Long, track: Int)
    external fun scopeOf(h: Long, bus: Int)
    external fun clip(h: Long, track: Int, slot: Int, len: Int, notes: IntArray, laneIds: IntArray, laneValues: FloatArray)
    external fun song(h: Long, blocks: IntArray, end: Int, loop: Boolean, a: Int, b: Int)
    external fun sample(h: Long, track: Int, pad: Int, l: FloatArray?, r: FloatArray?, rate: Int)
    external fun render(h: Long, out: FloatArray, frames: Int)
    external fun state(h: Long, bus: Int, out: FloatArray)
    external fun values(h: Long, bus: Int, v: FloatArray, auto: BooleanArray)
    external fun scope(h: Long, out: FloatArray)
    external fun taken(h: Long, out: IntArray): Boolean
    external fun wave(table: Int, at: Float, out: FloatArray)
}

/** What the engine reports to the screen once per frame, in the order jni.cpp writes it. */
class Live {
    val f = FloatArray(96); val values = FloatArray(NP); val auto = BooleanArray(NP); val scope = FloatArray(1024)
    val pos get() = f[0]; val playing get() = f[1] > .5f; val load get() = f[2]; val dropouts get() = f[3].toInt(); val reduction get() = f[4]; val voices get() = f[5].toInt()
    fun slot(t: Int) = f[6 + t * 3].toInt(); fun queued(t: Int) = f[7 + t * 3].toInt(); fun clipPos(t: Int) = f[8 + t * 3]
    fun peak(b: Int, c: Int) = f[30 + b * 2 + c]; fun flash(pad: Int) = f[52 + pad]; fun fx(slot: Int) = f[68 + slot]; val env get() = f[72]
}
