package app.soundpad

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.*
import android.window.OnBackInvokedDispatcher

class MainActivity : Activity() {
    lateinit var studio: Studio; private set
    lateinit var ui: Ui; private set
    private var running = false; private var pad = 0
    private val tick = object : Choreographer.FrameCallback { override fun doFrame(t: Long) { if (running) { ui.frame(); Choreographer.getInstance().postFrameCallback(this) } } }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b); studio = Studio(this); studio.begin(); ui = Ui(this, studio); setContentView(ui); ui.requestFocus()
        ui.onImport = { p -> pad = p; try { @Suppress("DEPRECATION") startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("audio/*"), 1) } catch (_: android.content.ActivityNotFoundException) { studio.say("This device has no file picker") } }
        window.insetsController?.apply { hide(WindowInsets.Type.systemBars()); systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE }
        // the system's back gesture goes one step back in the app and never closes it by accident
        onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT) { ui.act(Act.BACK, true, false); ui.act(Act.BACK, false, false) }
    }
    override fun onResume() { super.onResume(); studio.resume(); running = true; ui.poke(); Choreographer.getInstance().postFrameCallback(tick) }
    override fun onPause() { running = false; ui.input.clear(); studio.pause(); super.onPause() }
    override fun dispatchKeyEvent(e: KeyEvent) = ui.input.key(e) || super.dispatchKeyEvent(e)
    override fun dispatchGenericMotionEvent(e: MotionEvent) = ui.input.motion(e) || super.dispatchGenericMotionEvent(e)
    @Deprecated("Deprecated in Java") override fun onActivityResult(q: Int, r: Int, d: Intent?) { if (q == 1 && r == RESULT_OK) d?.data?.let { studio.import(it, pad) } }
}
