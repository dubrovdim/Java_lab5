package ua.kpi.comsys.java;

import ua.kpi.comsys.polyglot.java.JavaServerLogRepository;
import ua.kpi.comsys.polyglot.java.LogAnalysisReport;
import ua.kpi.comsys.polyglot.kotlin.RepositoryExtensionsKt;
import ua.kpi.comsys.polyglot.kotlin.ServerTelemetryProcessor;

import java.io.IOException;
import java.util.concurrent.CompletableFuture;

public class HybridApp {
    public static void main(String[] args) {
        System.out.println("=== Java 25 - Kotlin Polyglot Interop Application ===");
        var repo = new JavaServerLogRepository();
        String badge = RepositoryExtensionsKt.clusterBadge(repo);
        System.out.println("Extension Result: " + badge);

        try (var service = new ServerTelemetryProcessor(repo)) {
            CompletableFuture<LogAnalysisReport> future = service.analyzeLogsAsync("SERVER-01");
            var result = future.join();
            System.out.println("Processed result: " + result);

            var staticResult = ServerTelemetryProcessor.analyzeLogsAsync(repo, "SERVER-02", 0, 2).join();
            System.out.println("Static facade result: " + staticResult);
        } catch (IOException exception) {
            throw new IllegalStateException("Cannot launch log analysis", exception);
        }
    }
}
