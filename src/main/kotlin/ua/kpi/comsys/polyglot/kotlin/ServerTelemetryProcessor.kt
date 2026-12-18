package ua.kpi.comsys.polyglot.kotlin

import java.io.IOException
import java.io.UncheckedIOException
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.future.future
import ua.kpi.comsys.polyglot.java.JavaServerLogRepository
import ua.kpi.comsys.polyglot.java.LogAnalysisReport
import ua.kpi.comsys.polyglot.java.LogChunkRequest

class ServerTelemetryProcessor(
    private val repository: JavaServerLogRepository
) : AutoCloseable {
    private val LoomDispatcher =
        Executors.newVirtualThreadPerTaskExecutor().asCoroutineDispatcher()
    private val scope = CoroutineScope(SupervisorJob() + LoomDispatcher)
    private val closed = AtomicBoolean(false)

    suspend fun analyzeServerLogs(request: LogChunkRequest): LogAnalysisReport = coroutineScope {
        val startTime = System.nanoTime()
        val counts = (request.startChunk()..request.endChunk()).map { index ->
            async(LoomDispatcher) {
                val logs = try {
                    repository.fetchLogChunk(request.serverId(), index) ?: ""
                } catch (exception: UncheckedIOException) {
                    throw exception.cause ?: exception
                }
                Pair(countOccurrences(logs, "ERROR"), countOccurrences(logs, "WARN"))
            }
        }.awaitAll()

        LogAnalysisReport(
            request.serverId(),
            counts.sumOf { it.first },
            counts.sumOf { it.second },
            (System.nanoTime() - startTime) / 1_000_000
        )
    }

    @JvmOverloads
    @Throws(IOException::class)
    fun analyzeLogsAsync(
        serverId: String,
        startChunk: Int = 0,
        endChunk: Int = 5
    ): CompletableFuture<LogAnalysisReport> {
        if (closed.get()) throw IOException("Telemetry processor is closed")
        val request = LogChunkRequest(serverId, startChunk, endChunk)
        return scope.future { analyzeServerLogs(request) }
    }

    override fun close() {
        if (closed.compareAndSet(false, true)) {
            scope.cancel()
            LoomDispatcher.close()
        }
    }

    private fun countOccurrences(text: String, word: String): Int =
        text.split(WHITESPACE).count { it.equals(word, ignoreCase = true) }

    companion object {
        private val WHITESPACE = "\\s+".toRegex()

        @JvmStatic
        @JvmOverloads
        @Throws(IOException::class)
        fun analyzeLogsAsync(
            repository: JavaServerLogRepository,
            serverId: String,
            startChunk: Int = 0,
            endChunk: Int = 5
        ): CompletableFuture<LogAnalysisReport> {
            val service = ServerTelemetryProcessor(repository)
            try {
                val future = service.analyzeLogsAsync(serverId, startChunk, endChunk)
                future.whenComplete { _, _ -> service.close() }
                return future
            } catch (failure: Throwable) {
                service.close()
                throw failure
            }
        }
    }
}
