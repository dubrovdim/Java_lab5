package ua.kpi.comsys.polyglot.kotlin

import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import ua.kpi.comsys.polyglot.java.JavaServerLogRepository
import ua.kpi.comsys.polyglot.java.LogChunkRequest

class ServerTelemetryProcessorTest {
    @Test
    fun analyzesJavaRecordDirectlyFromKotlinCoroutine() {
        val repository = JavaServerLogRepository()
        ServerTelemetryProcessor(repository).use { service ->
            runBlocking {
                val report = service.analyzeServerLogs(LogChunkRequest("SERVER-02", 0, 2))
                assertEquals("SERVER-02", report.serverId())
                assertEquals(1, report.totalErrors())
                assertEquals(3, report.totalWarnings())
                assertTrue(report.durationMs() >= 0)
            }
        }
    }

    @Test
    fun usesKotlinExtensionAndNullSafeRepositoryResult() {
        val repository = JavaServerLogRepository()
        assertEquals("=== CLUSTER: EU-WEST-COMSYS ===", repository.clusterBadge())
        val missing: String? = repository.fetchLogChunk("UNKNOWN", 0)
        assertEquals("", missing ?: "")
    }
}
