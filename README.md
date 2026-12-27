# Java Reliability Lab

Small, production-minded Java examples about reliability: idempotency, retries, deduplication, outbox, and circuit breakers.

Each example is tiny, documented, and tested. The goal is to show one idea clearly, along with the notes you need before using it in a real system.

## Examples

| # | Name | Idea |
|---|------|------|
| 01 | [Idempotency key](docs/01-idempotency-key.md) | Run an operation once per key, so client retries do not duplicate its effect. |
| 02 | [Retry with backoff and jitter](docs/02-retry-backoff-jitter.md) | Retry temporary failures with growing, randomized delays, so clients do not overload a recovering service. |
| 03 | [Circuit breaker](docs/03-circuit-breaker.md) | Stop calling a dependency that keeps failing, then test it with one call before trusting it again. |

## How to run

Requires Java 21 and Maven.

```bash
mvn test
```

## About

Built by Felipe da Rosa, senior software engineer working on distributed systems and high-volume ingestion pipelines.
