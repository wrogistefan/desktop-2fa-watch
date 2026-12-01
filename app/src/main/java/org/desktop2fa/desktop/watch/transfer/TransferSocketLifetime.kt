package org.desktop2fa.desktop.watch.transfer

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Cancellation wakes the selector immediately and still joins the blocking worker before returning. */
internal suspend fun TransferSocketReactor.runOwned(): TransferSocketReactor.Result = coroutineScope {
    val cancellation = launch(start = CoroutineStart.UNDISPATCHED) {
        try { awaitCancellation() } finally { requestStop() }
    }
    // Even cancellation before IO dispatch must enter run() and close the owned socket.
    // With no selector yet, requestStop stores the flag; run observes it and reaches transport finally.
    try { withContext(NonCancellable + Dispatchers.IO) { run() } }
    finally {
        requestStop()
        withContext(NonCancellable) { cancellation.cancelAndJoin() }
    }
}
