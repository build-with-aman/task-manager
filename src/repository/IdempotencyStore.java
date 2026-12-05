package repository;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Thread-safe Singleton in-memory store mapping idempotency keys to request fingerprints
 * and their stored successful outcomes.
 */
public final class IdempotencyStore {

    private static volatile IdempotencyStore instance;

    private final Map<String, IdempotencyRecord> records = new HashMap<>();
    private final Map<String, Object> keyLocks = new HashMap<>();

    private IdempotencyStore() {
    }

    public static IdempotencyStore getInstance() {
        if (instance == null) {
            synchronized (IdempotencyStore.class) {
                if (instance == null) {
                    instance = new IdempotencyStore();
                }
            }
        }
        return instance;
    }

    /**
     * Returns an existing record for the given key if present.
     */
    public synchronized Optional<IdempotencyRecord> find(String key) {
        if (key == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(records.get(key));
    }

    /**
     * Stores a successful outcome for the given key and fingerprint.
     */
    public synchronized void store(String key, String fingerprint, int statusCode, Object response) {
        if (key == null || key.isBlank()) {
            return;
        }
        records.put(key, new IdempotencyRecord(fingerprint, statusCode, response));
    }

    /**
     * Returns a per-key synchronization monitor so concurrent retries with the same key
     * execute atomically without blocking unrelated keys.
     */
    public synchronized Object lockFor(String key) {
        return keyLocks.computeIfAbsent(key, k -> new Object());
    }

    /**
     * Clears all stored idempotency records and locks (intended for tests).
     */
    public synchronized void clear() {
        records.clear();
        keyLocks.clear();
    }

    /**
     * Immutable record binding a request fingerprint to a cached successful response.
     */
    public static final class IdempotencyRecord {

        private final String fingerprint;
        private final int statusCode;
        private final Object response;

        public IdempotencyRecord(String fingerprint, int statusCode, Object response) {
            this.fingerprint = fingerprint;
            this.statusCode = statusCode;
            this.response = response;
        }

        public String getFingerprint() {
            return fingerprint;
        }

        public int getStatusCode() {
            return statusCode;
        }

        public Object getResponse() {
            return response;
        }
    }
}
