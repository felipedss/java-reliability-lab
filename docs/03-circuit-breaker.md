# 03. Circuit breaker

## The problem

A service you depend on goes down. Every call to it waits for a timeout before failing.

1. Requests pile up, each one holding a thread while it waits.
2. Your service runs out of threads and stops answering, even for work that does not need the broken dependency.
3. The dependency keeps receiving calls while it tries to recover.

One failure has spread to a healthy service. Failing fast would have contained it.

## How it works

The circuit breaker sits in front of the call and has three states:

- **CLOSED:** calls go through. Consecutive failures are counted, and any success resets the count.
- **OPEN:** calls are rejected at once with `CircuitBreakerOpenException`, without running the operation.
- **HALF_OPEN:** after the wait, one trial call goes through. Success closes the circuit, failure opens it again.

```text
CLOSED    -- N consecutive failures --> OPEN
OPEN      -- wait has passed ---------> HALF_OPEN
HALF_OPEN -- trial call succeeds -----> CLOSED
HALF_OPEN -- trial call fails --------> OPEN
```

```java
CircuitBreaker breaker = new CircuitBreaker(5, Duration.ofSeconds(30), Clock.systemUTC());

try {
    return breaker.execute(() -> recommendations.fetch(userId));
} catch (CircuitBreakerOpenException e) {
    return List.of(); // Show the page without recommendations.
}
```

Use one shared instance per dependency. A new instance per request would never see enough failures to open.

There is no background timer. The change from OPEN to HALF_OPEN happens on the first call after the wait. The clock is injected, so the tests control time and never sleep.

Code: [CircuitBreaker.java](../src/main/java/dev/felipedss/reliability/circuitbreaker/CircuitBreaker.java), tests: [CircuitBreakerTest.java](../src/test/java/dev/felipedss/reliability/circuitbreaker/CircuitBreakerTest.java).

## When to use it

- Remote calls that can fail for a while or become slow, such as HTTP APIs or databases.
- Cases with a reasonable fallback, such as cached data, a default value, or a quick error.

## When not to use it

- Local, in-memory code, which has no remote dependency to protect.
- Brief, isolated failures. A [retry with backoff](02-retry-backoff-jitter.md) is enough.
- Work that must not be dropped. Put it in a queue, so it can be processed after the dependency recovers.

## Production notes

- **Timeouts:** the breaker does not limit how long a call takes. Without a timeout on the call itself, a trial call that hangs keeps the circuit in HALF_OPEN and every other call is rejected.
- **Which failures count:** here every exception counts. In a real system, ignore errors caused by the request itself, such as HTTP 400, because they do not mean the service is down.
- **Failure rate:** consecutive failures are simple, but a service that fails half of its calls may never open the circuit. Libraries use a failure rate over a sliding window.
- **With retries:** treat `CircuitBreakerOpenException` as non retryable, or the retries will only hit an open circuit.
- **Scope:** the state lives in one process, so each instance of your service opens its own circuit.
- **Observability:** record state changes and alert when a circuit opens.
- **Libraries:** Resilience4j covers these points.
