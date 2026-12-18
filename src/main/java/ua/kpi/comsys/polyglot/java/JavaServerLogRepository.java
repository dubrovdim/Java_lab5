package ua.kpi.comsys.polyglot.java;

import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;

public class JavaServerLogRepository {
    private final Map<String, Map<Integer, String>> logs = Map.of(
        "SERVER-01", Map.of(
            0, "INFO startup WARN slow-response ERROR timeout",
            1, "INFO connection ERROR unavailable WARN retry",
            2, "INFO ready warn cache WARN latency",
            3, "error disconnected ERROR reset INFO reconnect",
            5, "INFO healthy WARN memory ERROR disk"
        ),
        "SERVER-02", Map.of(
            0, "INFO startup INFO ready",
            1, "WARN delayed ERROR failed",
            2, "WARN queue WARN load"
        )
    );

    public @Nullable String fetchLogChunk(String serverId, int chunkIndex) {
        Objects.requireNonNull(serverId, "Server ID required");
        try {
            Thread.sleep(ThreadLocalRandom.current().nextInt(150, 251));
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new UncheckedIOException(new IOException("Log fetch interrupted", exception));
        }
        return logs.getOrDefault(serverId, Map.of()).get(chunkIndex);
    }

    public String getClusterRegion() {
        return "EU-WEST-COMSYS";
    }
}
