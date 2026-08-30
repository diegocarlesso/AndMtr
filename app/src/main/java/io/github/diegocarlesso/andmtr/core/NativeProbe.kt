package io.github.diegocarlesso.andmtr.core

import java.io.Closeable
import java.net.Inet6Address
import java.net.InetAddress

/**
 * Thin JNI bridge over `libandmtr.so`. Everything here mirrors `andmtr_probe.c`.
 */
object NativeProbe {

    const val ST_TIMEOUT = 0
    const val ST_TTL_EXPIRED = 1
    const val ST_REPLY = 2
    const val ST_UNREACHABLE = 3
    const val ST_LOCAL_ERROR = 4

    /** True when the native library loaded; false leaves the app usable but unable to probe. */
    val isAvailable: Boolean = runCatching { System.loadLibrary("andmtr") }.isSuccess

    /** Returns the native handle, or 0 on failure with the errno written to [outErr]. */
    @JvmStatic external fun nativeOpen(ipv6: Int, mode: Int, outErr: IntArray): Long
    @JvmStatic external fun nativeClose(handle: Long)
    @JvmStatic external fun nativeProbe(
        handle: Long,
        dest: ByteArray,
        ttl: Int,
        seq: Int,
        payloadSize: Int,
        timeoutMs: Int,
        outAddr: ByteArray,
        outInfo: IntArray,
    ): Int

    /**
     * Reports what kind of socket this device hands out: 1 = unprivileged ICMP socket (the normal
     * case), 2 = raw socket only (rooted), negative errno when neither can be opened.
     */
    @JvmStatic external fun nativeSelfTest(ipv6: Int): Int
}

/** Outcome of a single probe. [rttMicros] is only meaningful when [status] is not a timeout. */
data class ProbeOutcome(
    val status: Int,
    val address: InetAddress?,
    val rttMicros: Int,
    val icmpType: Int = 0,
    val icmpCode: Int = 0,
    val errno: Int = 0,
) {
    val answered: Boolean
        get() = status == NativeProbe.ST_TTL_EXPIRED ||
            status == NativeProbe.ST_REPLY ||
            status == NativeProbe.ST_UNREACHABLE

    companion object {
        val TIMEOUT = ProbeOutcome(NativeProbe.ST_TIMEOUT, null, 0)
    }
}

/**
 * One socket, used by one hop worker. Keeping them separate means the kernel does the
 * demultiplexing for us: a reply can only land on the socket that sent the probe.
 */
class ProbeSocket private constructor(
    private val handle: Long,
    private val ipv6: Boolean,
) : Closeable {

    private val outAddr = ByteArray(16)
    private val outInfo = IntArray(4)
    private var closed = false

    fun probe(dest: ByteArray, ttl: Int, seq: Int, payloadSize: Int, timeoutMs: Int): ProbeOutcome {
        if (closed) return ProbeOutcome.TIMEOUT
        val status = NativeProbe.nativeProbe(
            handle, dest, ttl, seq and 0xFFFF, payloadSize, timeoutMs, outAddr, outInfo,
        )
        if (status < 0) {
            return ProbeOutcome(NativeProbe.ST_LOCAL_ERROR, null, 0, errno = -status)
        }
        if (status == NativeProbe.ST_TIMEOUT) return ProbeOutcome.TIMEOUT

        val len = outInfo[3]
        val address = if (len == 4 || len == 16) {
            runCatching { InetAddress.getByAddress(outAddr.copyOf(len)) }.getOrNull()
        } else {
            null
        }
        return ProbeOutcome(status, address, outInfo[0], outInfo[1], outInfo[2])
    }

    override fun close() {
        if (closed) return
        closed = true
        NativeProbe.nativeClose(handle)
    }

    companion object {
        /** Returns null when the socket could not be created (the errno is in [lastErrno]). */
        @Volatile
        var lastErrno: Int = 0
            private set

        fun open(target: InetAddress, mode: ProbeMode): ProbeSocket? {
            if (!NativeProbe.isAvailable) return null
            val ipv6 = target is Inet6Address
            val error = IntArray(1)
            // Never test the handle's sign: it is a pointer, and Android heap addresses
            // (0xb400007...) come back through Long with the top bit set.
            val handle = NativeProbe.nativeOpen(if (ipv6) 1 else 0, mode.nativeValue, error)
            if (handle == 0L) {
                lastErrno = error[0]
                return null
            }
            return ProbeSocket(handle, ipv6)
        }
    }
}
