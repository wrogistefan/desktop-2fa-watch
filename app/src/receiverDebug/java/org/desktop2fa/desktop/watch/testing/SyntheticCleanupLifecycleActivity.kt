package org.desktop2fa.desktop.watch.testing

import android.app.Activity
import android.os.Bundle
import android.widget.TextView

/** Non-exported receiverDebug-only lifecycle fixture. No session, file, preference or network API. */
internal class SyntheticCleanupLifecycleActivity : Activity() {
    companion object {
        // Set/cleared on Android Main by the explicitly opted-in instrumentation test.
        var destroyed: (() -> Unit)? = null
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(TextView(this).apply { text = "Synthetic cleanup lifecycle test" })
    }
    override fun onDestroy() {
        val callback = destroyed
        destroyed = null
        try { callback?.invoke() } finally { super.onDestroy() }
    }
}
