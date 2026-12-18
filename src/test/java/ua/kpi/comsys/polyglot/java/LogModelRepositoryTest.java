package ua.kpi.comsys.polyglot.java;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.UncheckedIOException;

import static org.junit.jupiter.api.Assertions.*;

class LogModelRepositoryTest {
    @Test
    void createsRequestAndReportRecords() {
        var request = new LogChunkRequest("SERVER-01", 0, 5);
        assertTrue(request.getClass().isRecord());
        assertEquals("SERVER-01", request.serverId());
        assertEquals(0, request.startChunk());
        assertEquals(5, request.endChunk());

        var report = new LogAnalysisReport("SERVER-01", 5, 5, 200);
        assertTrue(report.getClass().isRecord());
        assertEquals("SERVER-01", report.serverId());
        assertEquals(5, report.totalErrors());
        assertEquals(5, report.totalWarnings());
        assertEquals(200, report.durationMs());
    }

    @ParameterizedTest
    @CsvSource({"-1,5", "5,4", "-1,-1", "0,-1"})
    void rejectsInvalidChunkBoundaries(int start, int end) {
        assertThrows(IllegalArgumentException.class, () -> new LogChunkRequest("SERVER-01", start, end));
    }

    @Test
    void allowsSingleChunk() {
        assertEquals(4, new LogChunkRequest("SERVER-01", 4, 4).endChunk());
    }

    @Test
    void rejectsNullServerId() {
        assertThrows(NullPointerException.class, () -> new LogChunkRequest(null, 0, 5));
        assertThrows(NullPointerException.class, () -> new LogAnalysisReport(null, 0, 0, 0));
    }

    @ParameterizedTest
    @CsvSource({"-1,0,0", "0,-1,0", "0,0,-1"})
    void rejectsNegativeReportValues(int errors, int warnings, long duration) {
        assertThrows(IllegalArgumentException.class,
            () -> new LogAnalysisReport("SERVER-01", errors, warnings, duration));
    }

    @Test
    void fetchesKnownLogAndRegion() {
        var repository = new JavaServerLogRepository();
        assertEquals("EU-WEST-COMSYS", repository.getClusterRegion());
        assertEquals("INFO startup WARN slow-response ERROR timeout",
            repository.fetchLogChunk("SERVER-01", 0));
    }

    @ParameterizedTest
    @CsvSource({"SERVER-01,4", "SERVER-02,8", "UNKNOWN,0", "SERVER-01,-1"})
    void missingChunksReturnNull(String serverId, int index) {
        assertNull(new JavaServerLogRepository().fetchLogChunk(serverId, index));
    }

    @Test
    void simulatesBlockingIoDelay() {
        long start = System.nanoTime();
        new JavaServerLogRepository().fetchLogChunk("SERVER-01", 0);
        assertTrue((System.nanoTime() - start) / 1_000_000 >= 150);
    }

    @Test
    void rejectsNullFetchId() {
        assertThrows(NullPointerException.class, () -> new JavaServerLogRepository().fetchLogChunk(null, 0));
    }

    @Test
    void preservesInterruptStatusOnFailedFetch() {
        var repository = new JavaServerLogRepository();
        Thread.currentThread().interrupt();
        try {
            var failure = assertThrows(UncheckedIOException.class,
                () -> repository.fetchLogChunk("SERVER-01", 0));
            assertInstanceOf(InterruptedException.class, failure.getCause().getCause());
            assertTrue(Thread.currentThread().isInterrupted());
        } finally {
            Thread.interrupted();
        }
    }
}
