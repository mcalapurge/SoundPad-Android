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

/** The running app and the hands of a player: buttons, sticks and fingers. */
abstract class Player {
    protected val ins = InstrumentationRegistry.getInstrumentation(); protected lateinit var sc: ActivityScenario<MainActivity>; protected lateinit var a: MainActivity
    protected val s get() = a.studio; protected val ui get() = a.ui
    @Before fun open() { val d = ins.targetContext.filesDir; File(d, "autosave.json").delete(); ins.targetContext.getSharedPreferences("soundpad", 0).edit().clear().commit(); sc = ActivityScenario.launch(MainActivity::class.java); sc.onActivity { a = it }; pause(300) }
    @After fun close() { sc.close() }
    protected fun <T> main(f: () -> T): T { var r: Result<T>? = null; ins.runOnMainSync { r = runCatching(f) }; return r!!.getOrThrow() }
    protected fun pause(ms: Long) = Thread.sleep(ms)
    protected fun until(what: String, ms: Long = 5000, f: () -> Boolean) { val t = System.currentTimeMillis(); while (System.currentTimeMillis() - t < ms) { if (main(f)) return; pause(20) }; fail("Waited for: $what") }
    protected fun down(k: Int) = main { a.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, k)) }; protected fun up(k: Int) = main { a.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, k)) }
    protected fun press(vararg k: Int) { for (x in k) { down(x); up(x) } }
    protected fun stick(axis: Int, v: Float) = main { val p = MotionEvent.PointerProperties().apply { id = 0 }; val c = MotionEvent.PointerCoords().apply { setAxisValue(axis, v) }; val t = android.os.SystemClock.uptimeMillis(); a.dispatchGenericMotionEvent(MotionEvent.obtain(t, t, MotionEvent.ACTION_MOVE, 1, arrayOf(p), arrayOf(c), 0, 0, 1f, 1f, 1, 0, InputDevice.SOURCE_JOYSTICK, 0)) }
    protected fun touch(type: Int, x: Float, y: Float) = main { val t = android.os.SystemClock.uptimeMillis(); val k = ui.width / 1280f; ui.onTouchEvent(MotionEvent.obtain(t, t, type, x * k, y * k, 0)) }
    protected fun tap(x: Float, y: Float) { touch(MotionEvent.ACTION_DOWN, x, y); touch(MotionEvent.ACTION_UP, x, y) }
    protected val A = KeyEvent.KEYCODE_BUTTON_A; protected val B = KeyEvent.KEYCODE_BUTTON_B; protected val X = KeyEvent.KEYCODE_BUTTON_X; protected val Y = KeyEvent.KEYCODE_BUTTON_Y; protected val UP = KeyEvent.KEYCODE_DPAD_UP; protected val DN = KeyEvent.KEYCODE_DPAD_DOWN; protected val LT = KeyEvent.KEYCODE_DPAD_LEFT; protected val RT = KeyEvent.KEYCODE_DPAD_RIGHT; protected val L1 = KeyEvent.KEYCODE_BUTTON_L1; protected val R1 = KeyEvent.KEYCODE_BUTTON_R1; protected val R2 = KeyEvent.KEYCODE_BUTTON_R2; protected val START = KeyEvent.KEYCODE_BUTTON_START; protected val SEL = KeyEvent.KEYCODE_BUTTON_SELECT; protected val L3 = KeyEvent.KEYCODE_BUTTON_THUMBL

    protected fun ctl(k: String) = ui.page.ctls.firstOrNull { it.key == k } ?: throw AssertionError("no control $k on ${ui.page.name}")
    /** Goes to a control and presses A. */
    protected fun tapOn(k: String) { main { ui.focus(ctl(k)) }; press(A) }
    /** Chooses the entry of the open menu that starts with [what]. */
    protected fun pick(what: String) { main { val m = ui.menu ?: throw AssertionError("no menu to pick $what from: ${s.message}"); m.sel = m.items.indexOfFirst { it.startsWith(what) }.also { assertTrue("no $what in ${m.items}", it >= 0) } }; press(A) }
    /** Answers the question for a text. */
    protected fun write(t: String) { main { val (e, d) = ui.typing ?: throw AssertionError("nothing asks for a text"); e.setText(t); d.getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick() }; ins.waitForIdleSync() }
    protected fun turn(k: String, v: Float) { main { ui.focus(ctl(k)) }; stick(MotionEvent.AXIS_Z, v); pause(250); stick(MotionEvent.AXIS_Z, 0f) }
    protected fun sound(n: String) = File(ins.targetContext.cacheDir, n).also { val w = FloatArray(12000) { i -> sin(i * .06f) * .7f }; Wav.write(it, Pcm(w, w, 44100)) }
}
