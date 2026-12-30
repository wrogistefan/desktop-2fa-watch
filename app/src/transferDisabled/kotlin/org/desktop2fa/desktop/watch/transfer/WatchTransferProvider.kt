package org.desktop2fa.desktop.watch.transfer

/** Ordinary builds cannot load JNI, even if a caller accidentally requests a provider. */
internal fun createWatchTransferNativeApi(): TransferNativeApi = error("Transfer native provider unavailable")
