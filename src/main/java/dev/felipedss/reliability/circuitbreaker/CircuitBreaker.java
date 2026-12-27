package dev.felipedss.reliability.circuitbreaker;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * Stops calling an operation that keeps failing, then tests whether it has recovered.
 *
 * <p>Thread-safe. The operation runs outside the lock, so calls do not wait for each other.
 */
public final class CircuitBreaker {

    /** The states of the circuit. */
    public enum State {
        /** Calls go through and consecutive failures are counted. */
        CLOSED,
        /** Calls are rejected until the open duration has passed. */
        OPEN,
        /** One trial call is running, and other calls are rejected. */
        HALF_OPEN
    }

    private final int failureThreshold;
    private final Duration openDuration;
    private final Clock clock;

    // Guarded by "this".
    private State state = State.CLOSED;
    private int consecutiveFailures;
    private Instant openedAt;

    /**
     * Creates a closed circuit breaker.
     *
     * @param failureThreshold consecutive failures that open the circuit
     * @param openDuration     how long to reject calls before allowing a trial call
     * @param clock            source of the current time
     */
    public CircuitBreaker(int failureThreshold, Duration openDuration, Clock clock) {
        if (failureThreshold < 1) {
            throw new IllegalArgumentException("failureThreshold must be at least 1");
        }
        Objects.requireNonNull(openDuration, "openDuration must not be null");
        if (!openDuration.isPositive()) {
            throw new IllegalArgumentException("openDuration must be positive");
        }
        this.failureThreshold = failureThreshold;
        this.openDuration = openDuration;
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    /**
     * Runs the operation if the circuit allows it. A failure reaches the caller unchanged.
     *
     * @param operation the operation to protect
     * @param <T>       the result type
     * @return the result of the operation
     * @throws CircuitBreakerOpenException if the call is rejected
     */
    public <T> T execute(Supplier<T> operation) {
        Objects.requireNonNull(operation, "operation must not be null");

        boolean trial = acquirePermission();
        T result;
        try {
            result = operation.get();
        } catch (Throwable failure) {
            onFailure(trial);
            throw failure;
        }
        onSuccess(trial);
        return result;
    }

    /**
     * Returns the current state. OPEN changes to HALF_OPEN on the next call to
     * {@link #execute}, not by itself when the time passes.
     *
     * @return the current state
     */
    public synchronized State state() {
        return state;
    }

    /** Rejects the call, or returns whether it is the trial call. */
    private synchronized boolean acquirePermission() {
        if (state == State.CLOSED) {
            return false;
        }
        if (state == State.OPEN && openDurationHasPassed()) {
            state = State.HALF_OPEN;
            return true;
        }
        throw new CircuitBreakerOpenException();
    }

    private boolean openDurationHasPassed() {
        return Duration.between(openedAt, clock.instant()).compareTo(openDuration) >= 0;
    }

    // A slow call may start in CLOSED and finish after the circuit has opened. Its result is
    // ignored, because only the trial call may move the circuit out of HALF_OPEN.

    private synchronized void onSuccess(boolean trial) {
        if (trial || state == State.CLOSED) {
            state = State.CLOSED;
            consecutiveFailures = 0;
        }
    }

    private synchronized void onFailure(boolean trial) {
        if (trial) {
            open();
        } else if (state == State.CLOSED && ++consecutiveFailures >= failureThreshold) {
            open();
        }
    }

    private void open() {
        state = State.OPEN;
        openedAt = clock.instant();
    }
}
