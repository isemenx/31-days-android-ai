package com.isem.thirtyonedaysofandroidai.domain

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Day 11: one on-device model in memory for the whole app. "Never keep two models loaded: on most
 * phones that alone runs out of memory." The chat (Day 10) and the bench (Day 11) each own an
 * engine, so before either loads one it [take]s the slot, and whoever held it is asked to let its
 * model go first. One app-wide instance (a Koin `single`).
 */
class ModelSlot {
    /** Closes the holder's model. Called from the new owner's coroutine, and awaited before it loads. */
    fun interface Release {
        suspend fun release()
    }

    private class Holder(val owner: Any, val release: Release)

    private val mutex = Mutex()
    private var holder: Holder? = null

    /** Makes [owner] the holder; the previous holder, if another, releases its model before this returns. */
    suspend fun take(owner: Any, release: Release) {
        val previous = mutex.withLock { holder.also { holder = Holder(owner, release) } }
        if (previous != null && previous.owner !== owner) previous.release.release()
    }

    /**
     * Makes [owner] the holder only if nobody else holds the slot, and says whether it did. For a load
     * the user didn't ask for (the Routing tab opening, Day 14), which must not stop a running bench.
     */
    suspend fun takeIfFree(owner: Any, release: Release): Boolean = mutex.withLock {
        val free = holder == null || holder?.owner === owner
        if (free) holder = Holder(owner, release)
        free
    }

    /** [owner] closed its model: nobody needs to be asked any more. */
    suspend fun leave(owner: Any) {
        mutex.withLock { if (holder?.owner === owner) holder = null }
    }
}
