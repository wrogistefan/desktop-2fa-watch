package org.desktop2fa.desktop.watch.testing

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity

/** Non-exported visual fixture. No MainActivity/session/storage/network initialization. */
class SyntheticVisualActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        setTurnScreenOn(true)
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
}
