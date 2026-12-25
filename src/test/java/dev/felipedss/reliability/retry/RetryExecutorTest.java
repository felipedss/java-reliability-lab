package dev.felipedss.reliability.retry;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class RetryExecutorTest {

    private final List<Duration> sleeps = new ArrayList<>();
    private final RetryExecutor executor = executorWith(3, sleeps::add);
    private int calls;

    @Test
    void succeedsOnFirstAttemptWithoutSleeping() {
        assertEquals("ok", executor.execute(() -> succeedAfter(0)));

        assertEquals(1, calls);
        assertEquals(List.of(), sleeps);
    }

    @Test
    void succeedsAfterTwoFailuresSleepingTwice() {
        assertEquals("ok", executor.execute(() -> succeedAfter(2)));

        assertEquals(3, calls);
        assertEquals(List.of(Duration.ofMillis(50), Duration.ofMillis(100)), sleeps);
    }

    @Test
    void throwsRetryExhaustedWithLastFailureAsCause() {
        RetryExhaustedException exhausted = assertThrows(
                RetryExhaustedException.class, () -> executor.execute(() -> succeedAfter(10)));

        assertEquals(3, exhausted.attempts());
        assertEquals("failure 3", exhausted.getCause().getMessage());
        assertEquals(3, calls);
        assertEquals(2, sleeps.size());
    }

    @Test
    void doesNotRetryNonRetryableFailure() {
        IllegalArgumentException failure = new IllegalArgumentException("invalid card");

        RuntimeException thrown = assertThrows(RuntimeException.class, () -> executor.execute(() -> {
            calls++;
            throw failure;
        }));

        assertSame(failure, thrown);
        assertEquals(1, calls);
        assertEquals(List.of(), sleeps);
    }

    @Test
    void stopsRetryingWhenInterruptedWhileWaiting() {
        RetryExecutor sleeping = executorWith(3, Sleeper.threadSleep());

        // The flag is already set, so Thread.sleep returns at once.
        Thread.currentThread().interrupt();
        RetryExhaustedException exhausted;
        try {
            exhausted = assertThrows(
                    RetryExhaustedException.class, () -> sleeping.execute(() -> succeedAfter(1)));
        } finally {
            // Also clears the flag, so it does not leak into other tests.
            assertTrue(Thread.interrupted(), "interrupt flag must be restored");
        }

        assertEquals(1, exhausted.attempts());
        assertEquals(1, calls);
    }

    @Test
    void maxAttemptsBelowOneIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> executorWith(0, sleeps::add));
    }

    private static RetryExecutor executorWith(int maxAttempts, Sleeper sleeper) {
        BackoffPolicy policy =
                new BackoffPolicy(Duration.ofMillis(100), Duration.ofSeconds(1), () -> 0.5);
        return new RetryExecutor(
                maxAttempts, policy, sleeper, failure -> failure instanceof TransientException);
    }

    private String succeedAfter(int failures) {
        calls++;
        if (calls <= failures) {
            throw new TransientException("failure " + calls);
        }
        return "ok";
    }

    private static final class TransientException extends RuntimeException {
        private TransientException(String message) {
            super(message);
        }
    }
}
