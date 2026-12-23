package dev.felipedss.reliability.idempotency;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class IdempotentExecutorTest {

    private final IdempotentExecutor executor = new IdempotentExecutor();
    private final AtomicInteger executions = new AtomicInteger();

    @Test
    void sameKeyExecutesOnceAndReturnsSameResultOnRetry() {
        String first = executor.execute("payment-123", this::charge);
        String retry = executor.execute("payment-123", this::charge);

        assertEquals("receipt-1", first);
        assertEquals(first, retry);
        assertEquals(1, executions.get());
        assertEquals(1, executor.processedKeys());
    }

    @Test
    void differentKeysExecuteSeparately() {
        String first = executor.execute("payment-123", this::charge);
        String second = executor.execute("payment-456", this::charge);

        assertEquals("receipt-1", first);
        assertEquals("receipt-2", second);
        assertEquals(2, executions.get());
        assertEquals(2, executor.processedKeys());
    }

    // Each execution returns a new receipt, so a duplicated charge is visible in the result.
    private String charge() {
        return "receipt-" + executions.incrementAndGet();
    }
}
