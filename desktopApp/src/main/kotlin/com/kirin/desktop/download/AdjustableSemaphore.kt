package com.kirin.desktop.download

import java.util.ArrayDeque
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal class AdjustableSemaphore(
    initialLimit: Int,
    private val maximumLimit: Int = 8,
) {
    private val mutex = Mutex()
    private val waiters = ArrayDeque<Waiter>()
    private var limit = initialLimit
    private var active = 0

    init {
        require(maximumLimit > 0) { "Maximum concurrency must be positive." }
        require(initialLimit in 1..maximumLimit) { "Initial concurrency is outside the supported range." }
    }

    suspend fun updateLimit(newLimit: Int) {
        require(newLimit in 1..maximumLimit) { "Concurrency is outside the supported range." }
        mutex.withLock {
            limit = newLimit
            grantAvailableLocked()
        }
    }

    suspend fun <T> withPermit(block: suspend () -> T): T {
        acquire()
        try {
            return block()
        } finally {
            release()
        }
    }

    private suspend fun acquire() {
        val waiter = mutex.withLock {
            if (active < limit) {
                active++
                null
            } else {
                Waiter().also(waiters::addLast)
            }
        } ?: return

        try {
            waiter.ready.await()
        } catch (cancelled: CancellationException) {
            mutex.withLock {
                if (!waiters.remove(waiter) && waiter.assigned) {
                    waiter.assigned = false
                    active--
                    grantAvailableLocked()
                }
            }
            throw cancelled
        }
    }

    private suspend fun release() {
        mutex.withLock {
            check(active > 0) { "Concurrency permit released without being acquired." }
            active--
            grantAvailableLocked()
        }
    }

    private fun grantAvailableLocked() {
        while (active < limit && waiters.isNotEmpty()) {
            val waiter = waiters.removeFirst()
            waiter.assigned = true
            active++
            if (!waiter.ready.complete(Unit)) {
                waiter.assigned = false
                active--
            }
        }
    }

    private class Waiter {
        val ready = CompletableDeferred<Unit>()
        var assigned: Boolean = false
    }
}
