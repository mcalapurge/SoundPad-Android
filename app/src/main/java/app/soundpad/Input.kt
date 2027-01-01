package app.soundpad

import android.content.SharedPreferences
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import kotlin.math.abs

/** What a button can do while moving around the screen. */
enum class Act(val label: String, val key: Int) {
    UP("Up", KeyEvent.KEYCODE_DPAD_UP), DOWN("Down", KeyEvent.KEYCODE_DPAD_DOWN), LEFT("Left", KeyEvent.KEYCODE_DPAD_LEFT), RIGHT("Right", KeyEvent.KEYCODE_DPAD_RIGHT),
    OK("Select / edit", KeyEvent.KEYCODE_BUTTON_A), BACK("Back", KeyEvent.KEYCODE_BUTTON_B), ALT("Delete / reset", KeyEvent.KEYCODE_BUTTON_X), FINE("Fine / second", KeyEvent.KEYCODE_BUTTON_Y),
    PAGE_L("Page left", KeyEvent.KEYCODE_BUTTON_L1), PAGE_R("Page right", KeyEvent.KEYCODE_BUTTON_R1), TRACK_L("Track left", KeyEvent.KEYCODE_BUTTON_L2), TRACK_R("Track right", KeyEvent.KEYCODE_BUTTON_R2),
    PLAY("Play / stop", KeyEvent.KEYCODE_BUTTON_START), MODE("Play mode", KeyEvent.KEYCODE_BUTTON_SELECT), REC("Record", KeyEvent.KEYCODE_BUTTON_THUMBL), UNDO("Undo", KeyEvent.KEYCODE_BUTTON_THUMBR)
}

/** Turns keys, the hat, triggers and sticks into actions. There are two button maps: one for moving around, one for play mode. */
class Input(private val prefs: SharedPreferences) {
    companion object {
        /** Play mode: twelve pads, then octave down and up. The order follows the 4 x 4 grid from the bottom left. */
        val PLAY = listOf(KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_BUTTON_Y, KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_X, KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_R1, KeyEvent.KEYCODE_BUTTON_L2, KeyEvent.KEYCODE_BUTTON_R2, KeyEvent.KEYCODE_BUTTON_THUMBL, KeyEvent.KEYCODE_BUTTON_THUMBR)
        const val PADS_ON = 12
        /** A computer keyboard works as well, which helps on the emulator. */
        private val KEYBOARD = mapOf(KeyEvent.KEYCODE_DPAD_CENTER to Act.OK, KeyEvent.KEYCODE_ENTER to Act.OK, KeyEvent.KEYCODE_BACK to Act.BACK, KeyEvent.KEYCODE_ESCAPE to Act.BACK, KeyEvent.KEYCODE_DEL to Act.ALT, KeyEvent.KEYCODE_SHIFT_LEFT to Act.FINE, KeyEvent.KEYCODE_Q to Act.PAGE_L, KeyEvent.KEYCODE_E to Act.PAGE_R, KeyEvent.KEYCODE_1 to Act.TRACK_L, KeyEvent.KEYCODE_2 to Act.TRACK_R, KeyEvent.KEYCODE_SPACE to Act.PLAY, KeyEvent.KEYCODE_TAB to Act.MODE, KeyEvent.KEYCODE_R to Act.REC, KeyEvent.KEYCODE_Z to Act.UNDO)
        fun label(c: Int) = when (c) { KeyEvent.KEYCODE_BUTTON_THUMBL -> "L3"; KeyEvent.KEYCODE_BUTTON_THUMBR -> "R3"; 0 -> "none"; else -> KeyEvent.keyCodeToString(c).removePrefix("KEYCODE_").removePrefix("BUTTON_").replace("DPAD_", "D-").replace('_', ' ') }
    }
    private val nav = IntArray(Act.entries.size) { prefs.getInt("nav$it", Act.entries[it].key) }; private val play = IntArray(PLAY.size) { prefs.getInt("play$it", PLAY[it]) }
    fun navKey(a: Act) = nav[a.ordinal]; fun playKey(i: Int) = play[i]
    /** Gives a job a new button. Whichever job had that button gets the old one, so nothing is ever left without a button. */
    private fun remap(m: IntArray, name: String, i: Int, code: Int) { val j = m.indexOf(code); if (j >= 0) m[j] = m[i]; m[i] = code; prefs.edit().apply { m.forEachIndexed { k, c -> putInt("$name$k", c) } }.apply() }
    fun mapNav(a: Act, code: Int) = remap(nav, "nav", a.ordinal, code); fun mapPlay(i: Int, code: Int) = remap(play, "play", i, code)
    fun defaults() { Act.entries.forEachIndexed { i, a -> nav[i] = a.key }; PLAY.forEachIndexed { i, c -> play[i] = c }; prefs.edit().apply { for (i in nav.indices) remove("nav$i"); for (i in play.indices) remove("play$i") }.apply() }

    interface Target { fun act(a: Act, down: Boolean, repeat: Boolean); fun pad(i: Int, down: Boolean); val playMode: Boolean }
    var target: Target? = null; var capture: ((Int) -> Unit)? = null; var lastKey = 0; var lastPad = false; private set
    /** Right stick, -1..1. */
    var turn = 0f; private set
    private val held = HashMap<Int, Any>(); private val axes = HashSet<Int>(); private var dir: Act? = null; private var next = 0L; private var since = 0L

    fun key(e: KeyEvent): Boolean {
        val c = e.keyCode; if (c == KeyEvent.KEYCODE_VOLUME_UP || c == KeyEvent.KEYCODE_VOLUME_DOWN || c == KeyEvent.KEYCODE_VOLUME_MUTE || c == KeyEvent.KEYCODE_POWER || c == KeyEvent.KEYCODE_HOME) return false
        val known = KeyEvent.isGamepadButton(c) || c in nav || c in play || c in KEYBOARD; if (!known && capture == null) return false
        if (e.repeatCount == 0) { if (e.action == KeyEvent.ACTION_DOWN) { lastPad = true; press(c) } else if (e.action == KeyEvent.ACTION_UP) release(c) }; return true
    }
    private fun press(c: Int) {
        lastKey = c; val cp = capture; if (cp != null) { capture = null; cp(c); return }; val t = target ?: return; if (c in held) return
        if (t.playMode) { val i = play.indexOf(c); if (i >= 0) { held[c] = i; t.pad(i, true); return } }
        val n = nav.indexOf(c); val a = if (n >= 0) Act.entries[n] else KEYBOARD[c] ?: return; held[c] = a; begin(a)
    }
    private fun begin(a: Act) { if (a <= Act.RIGHT) { dir = a; since = System.currentTimeMillis(); next = since + 320 }; target?.act(a, true, false) }
    /** Two buttons can hold the same thing, which ends with the last of them; a direction that is still held goes on. */
    private fun release(c: Int) { val h = held.remove(c) ?: return; if (held.containsValue(h)) return; if (h is Int) target?.pad(h, false) else if (h is Act) { if (dir == h) goOn(); target?.act(h, false, false) } }
    private fun goOn() { dir = held.values.filterIsInstance<Act>().firstOrNull { it <= Act.RIGHT }; since = System.currentTimeMillis(); next = since + 320 }
    fun motion(e: MotionEvent): Boolean {
        if (!e.isFromSource(InputDevice.SOURCE_JOYSTICK) || e.action != MotionEvent.ACTION_MOVE) return false; fun v(a: Int) = e.getAxisValue(a)
        fun edge(id: Int, x: Float, f: (Boolean) -> Unit) { val was = id in axes; val on = if (was) x > .35f else x > .6f; if (on != was) { if (on) { axes.add(id); lastPad = true } else axes.remove(id); f(on) } }
        fun asKey(c: Int, x: Float) = edge(c, x) { if (it) press(c) else release(c) }
        asKey(KeyEvent.KEYCODE_DPAD_LEFT, -v(MotionEvent.AXIS_HAT_X)); asKey(KeyEvent.KEYCODE_DPAD_RIGHT, v(MotionEvent.AXIS_HAT_X)); asKey(KeyEvent.KEYCODE_DPAD_UP, -v(MotionEvent.AXIS_HAT_Y)); asKey(KeyEvent.KEYCODE_DPAD_DOWN, v(MotionEvent.AXIS_HAT_Y))
        asKey(KeyEvent.KEYCODE_BUTTON_L2, maxOf(v(MotionEvent.AXIS_LTRIGGER), v(MotionEvent.AXIS_BRAKE))); asKey(KeyEvent.KEYCODE_BUTTON_R2, maxOf(v(MotionEvent.AXIS_RTRIGGER), v(MotionEvent.AXIS_GAS)))
        val x = v(MotionEvent.AXIS_X); val y = v(MotionEvent.AXIS_Y); val h = abs(x) > abs(y); fun stick(a: Act, q: Float) = edge(1000 + a.ordinal, q) { if (it) begin(a) else { if (dir == a) goOn(); target?.act(a, false, false) } }
        stick(Act.LEFT, if (h) -x else 0f); stick(Act.RIGHT, if (h) x else 0f); stick(Act.UP, if (h) 0f else -y); stick(Act.DOWN, if (h) 0f else y)
        fun big(a: Int, b: Int) = v(a).let { if (abs(it) > .12f) it else v(b) }
        val rx = big(MotionEvent.AXIS_Z, MotionEvent.AXIS_RX); val ry = -big(MotionEvent.AXIS_RZ, MotionEvent.AXIS_RY); val r = if (abs(rx) > abs(ry)) rx else ry; turn = if (abs(r) < .15f) 0f else r; if (turn != 0f) lastPad = true; return true
    }
    fun touched() { lastPad = false }
    fun frame(now: Long) { val d = dir ?: return; if (now >= next) { val t = now - since; next = now + if (t < 900) 95 else if (t < 2000) 55 else 30; target?.act(d, true, true) } }
    fun clear() { for (c in held.keys.toList()) release(c); axes.clear(); dir = null; turn = 0f }
}
