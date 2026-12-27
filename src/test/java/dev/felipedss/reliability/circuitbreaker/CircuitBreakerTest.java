package dev.felipedss.reliability.circuitbreaker;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.felipedss.reliability.circuitbreaker.CircuitBreaker.State;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class CircuitBreakerTest {

    private static final int THRESHOLD = 3;
    private static final Duration OPEN_DURATION = Duration.ofSeconds(30);

    private final MutableClock clock = new MutableClock();
    private final CircuitBreaker breaker = new CircuitBreaker(THRESHOLD, OPEN_DURATION, clock);
    private int calls;

    @Test
    void opensAfterConsecutiveFailures() {
        fail(THRESHOLD - 1);
        assertEquals(State.CLOSED, breaker.state());

        fail(1);
        assertEquals(State.OPEN, breaker.state());
    }

    @Test
    void rejectsCallsWhileOpenWithoutRunningTheOperation() {
        fail(THRESHOLD);
        clock.advance(OPEN_DURATION.minusMillis(1));

        assertThrows(CircuitBreakerOpenException.class, this::succeed);

        assertEquals(THRESHOLD, calls);
        assertEquals(State.OPEN, breaker.state());
    }

    @Test
    void successInHalfOpenClosesTheCircuit() {
        fail(THRESHOLD);
        clock.advance(OPEN_DURATION);

        assertEquals("ok", succeed());
        assertEquals(State.CLOSED, breaker.state());

        // The failure count starts again from zero.
        fail(THRESHOLD - 1);
        assertEquals(State.CLOSED, breaker.state());
    }

    @Test
    void failureInHalfOpenOpensTheCircuitAgain() {
        fail(THRESHOLD);
        clock.advance(OPEN_DURATION);

        fail(1);
        assertEquals(State.OPEN, breaker.state());

        // The full open duration applies again.
        clock.advance(OPEN_DURATION.minusMillis(1));
        assertThrows(CircuitBreakerOpenException.class, this::succeed);
        clock.advance(Duration.ofMillis(1));
        assertEquals("ok", succeed());
    }

    @Test
    void successInClosedResetsTheFailureCount() {
        fail(THRESHOLD - 1);
        succeed();
        fail(THRESHOLD - 1);

        assertEquals(State.CLOSED, breaker.state());
    }

    @Test
    void halfOpenAllowsOnlyOneTrialCall() {
        fail(THRESHOLD);
        clock.advance(OPEN_DURATION);

        // The second call arrives while the trial call is still running.
        breaker.execute(() -> {
            assertEquals(State.HALF_OPEN, breaker.state());
            return assertThrows(CircuitBreakerOpenException.class, this::succeed);
        });

        assertEquals(THRESHOLD, calls);
        assertEquals(State.CLOSED, breaker.state());
    }

    @Test
    void lateSuccessFromBeforeOpeningDoesNotCloseTheCircuit() {
        // This call starts in CLOSED, and the circuit opens before it finishes.
        breaker.execute(() -> {
            fail(THRESHOLD);
            return "late";
        });

        assertEquals(State.OPEN, breaker.state());
    }

    @Test
    void invalidArgumentsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> new CircuitBreaker(0, OPEN_DURATION, clock));
        assertThrows(IllegalArgumentException.class, () -> new CircuitBreaker(1, Duration.ZERO, clock));
    }

    private String succeed() {
        return breaker.execute(() -> {
            calls++;
            return "ok";
        });
    }

    private void fail(int times) {
        for (int i = 0; i < times; i++) {
            RuntimeException failure = new RuntimeException("service down");
            RuntimeException thrown = assertThrows(RuntimeException.class, () -> breaker.execute(() -> {
                calls++;
                throw failure;
            }));
            assertSame(failure, thrown);
        }
    }

    /** A clock that only moves when the test tells it to. */
    private static final class MutableClock extends Clock {
        private Instant now = Instant.EPOCH;

        private void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            throw new UnsupportedOperationException();
        }
    }
}
