# 02. Retry with exponential backoff and full jitter

## The problem

A call to another service fails because of a timeout, a dropped connection, or a brief overload. Trying again would probably work, but a naive retry can make things worse.

1. The service slows down and many requests fail at the same time.
2. Every client retries immediately, adding load to a service that is already struggling.
3. The retries fail too, and all clients retry again at the same moment.
4. The service cannot recover, because the retries arrive in synchronized waves.

The retry is a good idea. The timing is the bug.

## How it works

**Exponential backoff** doubles the maximum wait after each failure, up to a limit, so the service gets more room to recover. **Full jitter** picks a random wait between zero and that maximum, so clients that failed together do not retry together.

```text
capped = min(maxDelay, baseDelay * 2^(attempt - 1))
delay  = random value between 0 and capped
```

With a base of 100 ms and a maximum of 1 s, the upper limits are 100, 200, 400, 800, 1000, 1000 ms, and so on.

```java
RetryExecutor executor = new RetryExecutor(
        4,
        new BackoffPolicy(Duration.ofMillis(100), Duration.ofSeconds(1)),
        Sleeper.threadSleep(),
        failure -> failure instanceof UncheckedIOException);

String rate = executor.execute(() -> exchangeRates.fetch("EUR", "BRL"));
```

`maxAttempts` includes the first call, so 4 attempts means at most 3 retries. A non retryable failure reaches the caller unchanged. When the attempts run out, `RetryExhaustedException` carries the attempt count and the last failure as its cause.

If the thread is interrupted while waiting, the executor stops early with the same exception and leaves the interrupt flag set.

The randomness source and the sleeper are injected, so the tests are deterministic and never really wait.

Code: [RetryExecutor.java](../src/main/java/dev/felipedss/reliability/retry/RetryExecutor.java), [BackoffPolicy.java](../src/main/java/dev/felipedss/reliability/retry/BackoffPolicy.java), tests: [RetryExecutorTest.java](../src/test/java/dev/felipedss/reliability/retry/RetryExecutorTest.java), [BackoffPolicyTest.java](../src/test/java/dev/felipedss/reliability/retry/BackoffPolicyTest.java).

## When to use it

- Failures that are likely to be temporary, such as timeouts, dropped connections, or HTTP 503.
- Operations that are safe to repeat, such as reads or writes protected by an [idempotency key](01-idempotency-key.md).
- Many clients calling the same service, where synchronized retries would hurt.

## When not to use it

- Operations that are not idempotent. A timeout does not prove that nothing happened, so a retry may charge the card twice.
- Failures that will not fix themselves, such as invalid input, missing permissions, or a bug.
- Callers that cannot wait. If the user is gone before the last attempt, the work is wasted.

## Production notes

This version blocks the calling thread and keeps no state between calls. In a real system:

- **Timeouts:** set a timeout on each attempt and a deadline for the whole operation. Backoff limits the waits, not the time spent in the call itself.
- **Retry in one layer:** three layers with 3 attempts each can turn one request into 27 calls.
- **Retry budget:** limit retries to a share of total traffic, or add a circuit breaker, so a long outage does not multiply the load.
- **Server hints:** when the response includes `Retry-After`, respect it instead of the computed delay.
- **Observability:** record attempts and exhausted retries. Retries that always succeed can hide a growing problem.
- **Libraries:** Resilience4j and Spring Retry cover these patterns with metrics and configuration.
