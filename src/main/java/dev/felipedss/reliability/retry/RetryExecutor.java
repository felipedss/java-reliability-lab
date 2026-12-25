package dev.felipedss.reliability.retry;

import java.util.Objects;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Runs an operation again when it fails with a retryable failure, waiting between attempts.
 *
 * <p>Only use it with operations that are safe to repeat. A failed attempt may still have had an
 * effect, for example when the response was lost.
 */
public final class RetryExecutor {

    private final int maxAttempts;
    private final BackoffPolicy backoffPolicy;
    private final Sleeper sleeper;
    private final Predicate<Throwable> retryable;

    /**
     * Creates an executor.
     *
     * @param maxAttempts   total number of attempts, including the first one
     * @param backoffPolicy computes the delay before each retry
     * @param sleeper       waits between attempts
     * @param retryable     decides which failures are worth retrying
     */
    public RetryExecutor(
            int maxAttempts,
            BackoffPolicy backoffPolicy,
            Sleeper sleeper,
            Predicate<Throwable> retryable) {
        if (maxAttempts < 1) {
            throw new IllegalArgumentException("maxAttempts must be at least 1");
        }
        this.maxAttempts = maxAttempts;
        this.backoffPolicy = Objects.requireNonNull(backoffPolicy, "backoffPolicy must not be null");
        this.sleeper = Objects.requireNonNull(sleeper, "sleeper must not be null");
        this.retryable = Objects.requireNonNull(retryable, "retryable must not be null");
    }

    /**
     * Runs the operation until it succeeds, fails with a non retryable failure, or runs out of
     * attempts.
     *
     * <p>A non retryable failure reaches the caller unchanged. If the thread is interrupted while
     * waiting, no further attempt is made and the interrupt flag stays set.
     *
     * @param operation the operation to run
     * @param <T>       the result type
     * @return the result of the first successful attempt
     * @throws RetryExhaustedException if the last attempt fails, or if interrupted while waiting
     */
    public <T> T execute(Supplier<T> operation) {
        Objects.requireNonNull(operation, "operation must not be null");

        for (int attempt = 1; ; attempt++) {
            try {
                return operation.get();
            } catch (Throwable failure) {
                if (!retryable.test(failure)) {
                    throw failure;
                }
                if (attempt == maxAttempts) {
                    throw new RetryExhaustedException(attempt, failure);
                }
                sleeper.sleep(backoffPolicy.delayFor(attempt));
                // Without this check, an interrupted thread would retry with no delay at all.
                if (Thread.currentThread().isInterrupted()) {
                    throw new RetryExhaustedException(attempt, failure);
                }
            }
        }
    }
}
