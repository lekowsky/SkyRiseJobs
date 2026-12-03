package pl.skyrise.jobs.core.jobs;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class JobSession {

    private final String jobId;
    private final UUID playerId;
    private final Instant startedAt = Instant.now();
    private final Map<String, Object> attributes = new HashMap<>();

    public JobSession(String jobId, UUID playerId) {
        this.jobId = jobId;
        this.playerId = playerId;
    }

    public String jobId() {
        return jobId;
    }

    public UUID playerId() {
        return playerId;
    }

    public Instant startedAt() {
        return startedAt;
    }

    public Map<String, Object> attributes() {
        return attributes;
    }

    public void set(String key, Object value) {
        attributes.put(key, value);
    }

    @SuppressWarnings("unchecked")
    public <T> T get(String key, Class<T> type, T fallback) {
        Object value = attributes.get(key);
        return type.isInstance(value) ? (T) value : fallback;
    }
}
