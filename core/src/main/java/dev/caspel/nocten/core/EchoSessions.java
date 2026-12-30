package dev.caspel.nocten.core;

import java.util.ArrayDeque;
import java.util.List;
import java.util.Objects;

/** In-memory, local session history. Session times are caller-supplied epoch milliseconds. */
public final class EchoSessions {
    public record Session(String label, long startedAt, long endedAt, String address, String profile) {
        public Session(String label, long startedAt, long endedAt) {
            this(label, startedAt, endedAt, null, null);
        }

        public Session {
            Objects.requireNonNull(label);
            if (startedAt < 0 || endedAt < startedAt) throw new IllegalArgumentException("Invalid session time");
        }

        public long durationMs() { return endedAt - startedAt; }
    }

    private final int capacity;
    private final ArrayDeque<Session> history = new ArrayDeque<>();
    private String activeLabel;
    private long startedAt;

    public EchoSessions(int capacity) {
        if (capacity < 0) throw new IllegalArgumentException("Negative capacity");
        this.capacity = capacity;
    }

    public boolean isActive() { return activeLabel != null; }

    public void start(String label, long nowMs) {
        if (isActive()) throw new IllegalStateException("Session already active");
        if (nowMs < 0) throw new IllegalArgumentException("Negative session time");
        activeLabel = Objects.requireNonNull(label);
        startedAt = nowMs;
    }

    public Session end(long nowMs) {
        if (!isActive()) throw new IllegalStateException("No active session");
        Session session = new Session(activeLabel, startedAt, nowMs);
        activeLabel = null;
        if (capacity > 0) {
            if (history.size() == capacity) history.removeLast();
            history.addFirst(session);
        }
        return session;
    }

    public List<Session> history() { return List.copyOf(history); }
    public void clearHistory() { history.clear(); }
}
