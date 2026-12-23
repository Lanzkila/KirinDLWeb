package com.kirin.desktop.download

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AdjustableSemaphoreTest {
    @Test
    fun increasingLimitReleasesWaitingDownload() = runBlocking {
        val semaphore = AdjustableSemaphore(initialLimit = 1)
        val firstStarted = CompletableDeferred<Unit>()
        val releaseFirst = CompletableDeferred<Unit>()
        val first = launch {
            semaphore.withPermit {
                firstStarted.complete(Unit)
                releaseFirst.await()
            }
        }
        firstStarted.await()

        val secondStarted = CompletableDeferred<Unit>()
        val second = launch {
            semaphore.withPermit { secondStarted.complete(Unit) }
        }
        yield()
        assertFalse(secondStarted.isCompleted)

        semaphore.updateLimit(2)
        withTimeout(1000) { secondStarted.await() }
        second.join()
        releaseFirst.complete(Unit)
        first.join()
    }

    @Test
    fun decreasingLimitWaitsForActiveDownloadsBeforeStartingAnother() = runBlocking {
        val semaphore = AdjustableSemaphore(initialLimit = 2)
        val started = List(2) { CompletableDeferred<Unit>() }
        val releases = List(2) { CompletableDeferred<Unit>() }
        val active = started.indices.map { index ->
            launch {
                semaphore.withPermit {
                    started[index].complete(Unit)
                    releases[index].await()
                }
            }
        }
        started.forEach { it.await() }

        semaphore.updateLimit(1)
        val thirdStarted = CompletableDeferred<Unit>()
        val third = async {
            semaphore.withPermit { thirdStarted.complete(Unit) }
        }
        yield()
        assertFalse(thirdStarted.isCompleted)

        releases[0].complete(Unit)
        active[0].join()
        yield()
        assertFalse(thirdStarted.isCompleted)

        releases[1].complete(Unit)
        active[1].join()
        withTimeout(1000) { thirdStarted.await() }
        third.await()
        assertTrue(third.isCompleted)
    }

    @Test
    fun cancellingAWaitingDownloadDoesNotLeakAPermit() = runBlocking {
        val semaphore = AdjustableSemaphore(initialLimit = 1)
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val first = launch {
            semaphore.withPermit {
                started.complete(Unit)
                release.await()
            }
        }
        started.await()

        val cancelledWaiter = launch { semaphore.withPermit { error("Cancelled waiter must not run.") } }
        yield()
        cancelledWaiter.cancelAndJoin()

        release.complete(Unit)
        first.join()

        val nextStarted = CompletableDeferred<Unit>()
        semaphore.withPermit { nextStarted.complete(Unit) }
        assertTrue(nextStarted.isCompleted)
    }
}
