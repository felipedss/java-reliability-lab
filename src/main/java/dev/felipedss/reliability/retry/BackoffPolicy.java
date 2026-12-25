package dev.felipedss.reliability.retry;

import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.DoubleSupplier;

/**
 * Computes retry delays using exponential backoff with full jitter.
 *
 * <p>The delay before a retry is a random value between zero and
 * {@code min(maxDelay, baseDelay * 2^(attempt - 1))}.
 */
public final class BackoffPolicy {

    private final long baseNanos;
    private final long maxNanos;
    private final DoubleSupplier random;

    /**
     * Creates a policy that uses {@link ThreadLocalRandom} for jitter.
     *
     * @param baseDelay upper bound of the first delay
     * @param maxDelay  upper bound of every delay
     */
    public BackoffPolicy(Duration baseDelay, Duration maxDelay) {
        this(baseDelay, maxDelay, () -> ThreadLocalRandom.current().nextDouble());
    }

    /**
     * Creates a policy with a custom source of randomness.
     *
     * @param baseDelay upper bound of the first delay
     * @param maxDelay  upper bound of every delay
     * @param random    source of values in [0, 1)
     */
    public BackoffPolicy(Duration baseDelay, Duration maxDelay, DoubleSupplier random) {
        Objects.requireNonNull(baseDelay, "baseDelay must not be null");
        Objects.requireNonNull(maxDelay, "maxDelay must not be null");
        this.random = Objects.requireNonNull(random, "random must not be null");

        if (!baseDelay.isPositive()) {
            throw new IllegalArgumentException("baseDelay must be positive");
        }
        if (!maxDelay.isPositive()) {
            throw new IllegalArgumentException("maxDelay must be positive");
        }
        if (maxDelay.compareTo(baseDelay) < 0) {
            throw new IllegalArgumentException("maxDelay must not be smaller than baseDelay");
        }
        this.baseNanos = baseDelay.toNanos();
        this.maxNanos = maxDelay.toNanos();
    }

    /**
     * Returns the delay to wait before the given retry.
     *
     * @param attempt the retry attempt number, starting at 1
     * @return a random delay between zero and the capped exponential delay
     */
    public Duration delayFor(int attempt) {
        if (attempt < 1) {
            throw new IllegalArgumentException("attempt must be at least 1");
        }
        return Duration.ofNanos((long) (cappedNanos(attempt) * random.getAsDouble()));
    }

    private long cappedNanos(int attempt) {
        long delay = baseNanos;
        for (int i = 1; i < attempt; i++) {
            // Compare before doubling, so a large attempt number cannot overflow.
            if (delay > maxNanos / 2) {
                return maxNanos;
            }
            delay *= 2;
        }
        return delay;
    }
}
