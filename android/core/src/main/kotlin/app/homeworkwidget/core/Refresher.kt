package app.homeworkwidget.core

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class RefreshResult(val state: String, val snapshot: Snapshot?, val staleSince: Long?)

/** One refresh at a time; callers that arrive while one runs share its result. Never throws. */
class Refresher(
    private val store: Store,
    private val collect: suspend (token: String) -> Snapshot,
    private val now: () -> Long,
) {
    private val gate = Mutex()
    private var running: CompletableDeferred<RefreshResult>? = null

    suspend fun refresh(): RefreshResult {
        val (mine, deferred) = gate.withLock {
            running?.let { false to it } ?: (true to CompletableDeferred<RefreshResult>().also { running = it })
        }
        if (!mine) return deferred.await()
        val result = try { run() } finally { gate.withLock { running = null } }
        deferred.complete(result)
        return result
    }

    private suspend fun run(): RefreshResult {
        val token = store.getToken()
        val previous = store.loadSnapshot()
        val result = if (token == null) {
            RefreshResult("no_token", previous, null)
        } else try {
            val snapshot = collect(token)
            store.saveSnapshot(snapshot)
            store.logToken("ok", now())
            RefreshResult("ok", snapshot, null)
        } catch (e: TokenInvalidException) {
            store.logToken("invalid", now())
            RefreshResult("token_invalid", previous, null)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            RefreshResult("stale", previous, previous?.fetchedAt)
        }
        store.saveState(result.state, result.staleSince)
        return result
    }
}
