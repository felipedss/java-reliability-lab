package dev.felipedss.reliability.retry;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.List;
import java.util.Random;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class BackoffPolicyTest {

    private static final Duration BASE = Duration.ofMillis(100);
    private static final Duration MAX = Duration.ofMillis(1000);

    @Test
    void delayGrowsExponentiallyAndNeverExceedsMaxDelay() {
        // A fixed 0.5 always returns half of the capped delay: 100, 200, 400, 800, 1000, 1000.
        BackoffPolicy policy = new BackoffPolicy(BASE, MAX, () -> 0.5);

        List<Long> delays = IntStream.rangeClosed(1, 6)
                .mapToObj(attempt -> policy.delayFor(attempt).toMillis())
                .toList();

        assertEquals(List.of(50L, 100L, 200L, 400L, 500L, 500L), delays);
        assertEquals(Duration.ofMillis(500), policy.delayFor(Integer.MAX_VALUE));
    }

    @Test
    void jitterKeepsDelayBetweenZeroAndCappedDelay() {
        Duration capped = Duration.ofMillis(400);
        BackoffPolicy lowest = new BackoffPolicy(BASE, MAX, () -> 0.0);
        BackoffPolicy highest = new BackoffPolicy(BASE, MAX, () -> Math.nextDown(1.0));
        BackoffPolicy seeded = new BackoffPolicy(BASE, MAX, new Random(42)::nextDouble);

        assertEquals(Duration.ZERO, lowest.delayFor(3));
        assertTrue(highest.delayFor(3).compareTo(capped) <= 0);
        for (int i = 0; i < 1000; i++) {
            Duration delay = seeded.delayFor(3);
            assertTrue(!delay.isNegative() && delay.compareTo(capped) <= 0, "out of range: " + delay);
        }
    }

    @Test
    void invalidArgumentsAreRejected() {
        assertRejected(Duration.ZERO, MAX);
        assertRejected(Duration.ofMillis(-1), MAX);
        assertRejected(BASE, Duration.ZERO);
        assertRejected(BASE, Duration.ofMillis(-1));
        assertRejected(MAX, BASE);

        BackoffPolicy policy = new BackoffPolicy(BASE, MAX);
        assertThrows(IllegalArgumentException.class, () -> policy.delayFor(0));
    }

    private static void assertRejected(Duration baseDelay, Duration maxDelay) {
        assertThrows(IllegalArgumentException.class, () -> new BackoffPolicy(baseDelay, maxDelay));
    }
}
