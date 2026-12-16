package com.velocompanion.primary.platform

import android.content.Context
import android.os.PowerManager

/** A wake lock that the critical section must release. */
fun interface TimedWakeLockHandle {
    fun release()
}

/**
 * Platform seam for [PrimaryWakeLock], so the timeout and the `finally` release
 * are JVM facts instead of something only dumpsys can see (E01-REQ-85).
 */
fun interface WakeLockGateway {
    fun acquirePartial(tag: String, timeoutMillis: Long): TimedWakeLockHandle?
}

/**
 * The only way `primary` takes a wake lock (E01-REQ-85, ADR-010).
 *
 * Always `PARTIAL`, always with a timeout of at most 10 seconds, and always
 * released in `finally` — even when the guarded work throws. `companion` has no
 * equivalent on purpose: it never takes a wake lock.
 */
class PrimaryWakeLock(
    private val gateway: WakeLockGateway,
    private val timeoutMillis: Long = WAKE_LOCK_TIMEOUT_MILLIS,
) {
    init {
        require(timeoutMillis in 1L..WAKE_LOCK_TIMEOUT_MILLIS) {
            "primary wake lock timeout must be 1..$WAKE_LOCK_TIMEOUT_MILLIS ms"
        }
    }

    fun <T> withTimeout(block: () -> T): T {
        val handle = gateway.acquirePartial(TAG, timeoutMillis)
        try {
            return block()
        } finally {
            handle?.release()
        }
    }

    companion object {
        /** ADR-010: at most ten seconds. */
        const val WAKE_LOCK_TIMEOUT_MILLIS: Long = 10_000L

        /** Stable tag for dumpsys power. */
        const val TAG: String = "velocompanion:primary-identity"
    }
}

/** The Android side of [WakeLockGateway]: `PARTIAL` with a timeout. */
class AndroidWakeLockGateway(context: Context) : WakeLockGateway {

    private val powerManager: PowerManager? =
        context.applicationContext.getSystemService(PowerManager::class.java)

    override fun acquirePartial(tag: String, timeoutMillis: Long): TimedWakeLockHandle? {
        val lock = powerManager?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, tag) ?: return null
        return try {
            lock.acquire(timeoutMillis)
            TimedWakeLockHandle {
                try {
                    lock.release()
                } catch (ignored: RuntimeException) {
                    // The timeout already released it; nothing left to release.
                }
            }
        } catch (refused: RuntimeException) {
            null
        }
    }
}
