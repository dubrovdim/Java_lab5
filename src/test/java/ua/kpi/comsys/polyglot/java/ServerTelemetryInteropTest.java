package ua.kpi.comsys.polyglot.java;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import ua.kpi.comsys.polyglot.kotlin.RepositoryExtensionsKt;
import ua.kpi.comsys.polyglot.kotlin.ServerTelemetryProcessor;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Modifier;
import java.util.Set;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@Timeout(15)
class ServerTelemetryInteropTest {
    @Test
    void kotlinExtensionIsCallableAsJavaStaticMethod() {
        var result = RepositoryExtensionsKt.clusterBadge(new JavaServerLogRepository());
        assertEquals("=== CLUSTER: EU-WEST-COMSYS ===", result);
    }

    @Test
    void defaultInstanceOverloadAnalyzesSixChunks() throws IOException {
        try (var service = new ServerTelemetryProcessor(new JavaServerLogRepository())) {
            assertReport(service.analyzeLogsAsync("SERVER-01").join(), "SERVER-01", 5, 5);
        }
    }

    @Test
    void defaultEndChunkOverloadStartsAtGivenIndex() throws IOException {
        try (var service = new ServerTelemetryProcessor(new JavaServerLogRepository())) {
            assertReport(service.analyzeLogsAsync("SERVER-01", 2).join(), "SERVER-01", 3, 3);
        }
    }

    @ParameterizedTest
    @CsvSource({"0,0,1,1", "2,3,2,2", "4,4,0,0", "5,5,1,1", "0,5,5,5"})
    void analyzesInclusiveChunkRange(int start, int end, int errors, int warnings) throws IOException {
        try (var service = new ServerTelemetryProcessor(new JavaServerLogRepository())) {
            assertReport(service.analyzeLogsAsync("SERVER-01", start, end).join(),
                "SERVER-01", errors, warnings);
        }
    }

    @Test
    void unknownServerUsesEmptyLogFallback() throws IOException {
        try (var service = new ServerTelemetryProcessor(new JavaServerLogRepository())) {
            assertReport(service.analyzeLogsAsync("UNKNOWN").join(), "UNKNOWN", 0, 0);
        }
    }

    @Test
    void kotlinStaticFacadeSupportsAllJavaOverloads() throws IOException {
        var repo = new JavaServerLogRepository();
        assertReport(ServerTelemetryProcessor.analyzeLogsAsync(repo, "SERVER-02").join(),
            "SERVER-02", 1, 3);
        assertReport(ServerTelemetryProcessor.analyzeLogsAsync(repo, "SERVER-02", 1).join(),
            "SERVER-02", 1, 3);
        assertReport(ServerTelemetryProcessor.analyzeLogsAsync(repo, "SERVER-02", 2, 2).join(),
            "SERVER-02", 0, 2);
    }

    @Test
    void declaresCheckedIOExceptionAndStaticAbi() throws NoSuchMethodException {
        var instance = ServerTelemetryProcessor.class.getMethod("analyzeLogsAsync", String.class);
        assertArrayEquals(new Class<?>[]{IOException.class}, instance.getExceptionTypes());

        var facade = ServerTelemetryProcessor.class.getMethod(
            "analyzeLogsAsync", JavaServerLogRepository.class, String.class);
        assertTrue(Modifier.isStatic(facade.getModifiers()));
        assertArrayEquals(new Class<?>[]{IOException.class}, facade.getExceptionTypes());
    }

    @Test
    void countsOnlyExactWhitespaceSeparatedTokensIgnoringCase() throws IOException {
        var repository = new JavaServerLogRepository() {
            @Override
            public String fetchLogChunk(String serverId, int chunkIndex) {
                return "error ERROR\tErRoR\nWARN warn WARNING ERROR! ERROR_CODE";
            }
        };
        try (var service = new ServerTelemetryProcessor(repository)) {
            assertReport(service.analyzeLogsAsync("TEST", 0, 0).join(), "TEST", 3, 2);
        }
    }

    @Test
    void processesEveryChunkConcurrentlyOnVirtualThreads() throws Exception {
        var started = new CountDownLatch(4);
        Set<Integer> visited = ConcurrentHashMap.newKeySet();
        var repository = new JavaServerLogRepository() {
            @Override
            public @Nullable String fetchLogChunk(String serverId, int chunkIndex) {
                assertTrue(Thread.currentThread().isVirtual());
                visited.add(chunkIndex);
                started.countDown();
                try {
                    assertTrue(started.await(5, TimeUnit.SECONDS), "Chunks must run concurrently");
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    throw new AssertionError(exception);
                }
                return chunkIndex == 2 ? null : "ERROR WARN";
            }
        };
        try (var service = new ServerTelemetryProcessor(repository)) {
            var result = service.analyzeLogsAsync("TEST", 0, 3).get(10, TimeUnit.SECONDS);
            assertReport(result, "TEST", 3, 3);
            assertEquals(Set.of(0, 1, 2, 3), visited);
        }
    }

    @Test
    void propagatesIoFailureThroughCompletableFuture() throws IOException {
        var repository = new JavaServerLogRepository() {
            @Override
            public String fetchLogChunk(String serverId, int chunkIndex) {
                throw new UncheckedIOException(new IOException("Test I/O failure"));
            }
        };
        try (var service = new ServerTelemetryProcessor(repository)) {
            var future = service.analyzeLogsAsync("TEST", 0, 0);
            var failure = assertThrows(CompletionException.class, future::join);
            assertInstanceOf(IOException.class, failure.getCause());
            assertEquals("Test I/O failure", failure.getCause().getMessage());
        }
    }

    @Test
    void rejectsInvalidRangesAndNullIdAtFacadeBoundary() {
        try (var service = new ServerTelemetryProcessor(new JavaServerLogRepository())) {
            assertThrows(IllegalArgumentException.class, () -> service.analyzeLogsAsync("SERVER-01", -1, 5));
            assertThrows(IllegalArgumentException.class, () -> service.analyzeLogsAsync("SERVER-01", 5, 4));
            assertThrows(NullPointerException.class, () -> service.analyzeLogsAsync(null));
        }
    }

    @Test
    void rejectsCallsAfterCloseAndAllowsRepeatedClose() {
        var service = new ServerTelemetryProcessor(new JavaServerLogRepository());
        service.close();
        service.close();
        assertThrows(IOException.class, () -> service.analyzeLogsAsync("SERVER-01"));
    }

    private static void assertReport(LogAnalysisReport report, String serverId, int errors, int warnings) {
        assertEquals(serverId, report.serverId());
        assertEquals(errors, report.totalErrors());
        assertEquals(warnings, report.totalWarnings());
        assertTrue(report.durationMs() >= 0);
    }
}
