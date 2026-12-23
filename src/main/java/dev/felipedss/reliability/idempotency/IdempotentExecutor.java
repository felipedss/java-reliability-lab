package dev.felipedss.reliability.idempotency;

import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.function.Supplier;

/**
 * Executes an operation at most once per idempotency key.
 *
 * <p>The first call with a key runs the operation and stores its result. Any later call with the
 * same key returns the stored result without running the operation again. Concurrent calls with the
 * same key wait for the first one to finish, then receive its result.
 *
 * <p>If the operation throws, nothing is stored and the exception reaches the caller, so a later
 * call with the same key runs the operation again.
 *
 * <p>This version keeps results in memory, so it only protects a single process and it never
 * evicts keys. In production the map becomes a database table with a unique constraint on the key,
 * or Redis with a TTL, so that all instances share the same view and it survives restarts.
 */
public final class IdempotentExecutor {

    // Optional lets us remember null results, which computeIfAbsent would otherwise not store.
    private final ConcurrentMap<String, Optional<Object>> results = new ConcurrentHashMap<>();

    /**
     * Runs the operation if the key is new, otherwise returns the result stored for that key.
     *
     * <p>Always use a key with the same result type. The operation must not call this executor
     * again, because {@link ConcurrentHashMap#computeIfAbsent} does not allow recursive updates.
     *
     * @param key       unique identifier of the logical request, reused by the client on retries
     * @param operation the operation to protect
     * @param <T>       the result type
     * @return the result of the first successful execution for this key
     */
    @SuppressWarnings("unchecked")
    public <T> T execute(String key, Supplier<T> operation) {
        Objects.requireNonNull(key, "key must not be null");
        Objects.requireNonNull(operation, "operation must not be null");

        return (T) results
                .computeIfAbsent(key, ignored -> Optional.ofNullable(operation.get()))
                .orElse(null);
    }

    /**
     * Returns how many distinct keys were processed successfully.
     *
     * @return the number of stored keys
     */
    public int processedKeys() {
        return results.size();
    }
}
