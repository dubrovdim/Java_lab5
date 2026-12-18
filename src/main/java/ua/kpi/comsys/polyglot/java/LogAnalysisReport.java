package ua.kpi.comsys.polyglot.java;

import java.util.Objects;

public record LogAnalysisReport(String serverId, int totalErrors, int totalWarnings, long durationMs) {
    public LogAnalysisReport {
        Objects.requireNonNull(serverId, "Server ID required");
        if (totalErrors < 0 || totalWarnings < 0 || durationMs < 0) {
            throw new IllegalArgumentException("Report values cannot be negative");
        }
    }
}
