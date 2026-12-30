package org.desktop2fa.desktop.watch.transfer

/** Called lazily on the controller worker after reservation and CHALLENGE validation. */
internal fun createWatchTransferNativeApi(): TransferNativeApi = WatchTransferNativeApi
