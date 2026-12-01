package org.desktop2fa.desktop.watch.transfer

import org.desktop2fa.transfer.NativeCore

/** Compiled only with explicit native packaging. Instantiate only after acquiring the receive lease. */
internal object WatchTransferNativeApi : TransferNativeApi {
    override fun create(sid: ByteArray, wid: ByteArray, code: ByteArray) = NativeCore.create(0, sid, wid, code)
    override fun message(handle: Long) = NativeCore.message(handle)
    override fun finish(handle: Long, point: ByteArray) = NativeCore.finish(handle, point)
    override fun tlsStart(handle: Long) = NativeCore.tlsStart(handle)
    override fun tlsStep(handle: Long) = NativeCore.tlsStep(handle)
    override fun feed(handle: Long, data: ByteArray) = NativeCore.feed(handle, data)
    override fun drain(handle: Long, capacity: Int) = NativeCore.drain(handle, capacity)
    override fun write(handle: Long, data: ByteArray) = NativeCore.write(handle, data)
    override fun read(handle: Long, capacity: Int) = NativeCore.read(handle, capacity)
    override fun disconnect(handle: Long) = NativeCore.disconnect(handle)
    override fun close(handle: Long) = NativeCore.close(handle)
}
