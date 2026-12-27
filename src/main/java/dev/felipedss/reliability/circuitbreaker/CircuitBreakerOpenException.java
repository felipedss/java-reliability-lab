package dev.felipedss.reliability.circuitbreaker;

/** Thrown when the circuit breaker rejects a call without running the operation. */
public final class CircuitBreakerOpenException extends RuntimeException {

    public CircuitBreakerOpenException() {
        super("Circuit breaker is open, call rejected");
    }
}
