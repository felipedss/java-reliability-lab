# 01. Idempotency key

## The problem

A client asks a server to charge a card. The server charges it, but the response is lost because of a timeout or a dropped connection.

1. The client sends the request.
2. The server processes it successfully.
3. The response never reaches the client.
4. The client retries, because it cannot tell "failed" from "succeeded, but the response was lost".
5. The server charges the card again.

The retry is correct behavior. The duplicated effect is the bug.

## How the key solves it

The client generates a unique key for each logical request and sends the same key on every retry. The server stores the result under that key. When the key shows up again, the server returns the stored result instead of repeating the work.

```java
IdempotentExecutor executor = new IdempotentExecutor();

String first = executor.execute("payment-123", () -> payments.charge(order));
String retry = executor.execute("payment-123", () -> payments.charge(order));

// The card was charged once, and both calls return the same receipt.
```

Checking the key and running the operation must be atomic. A separate "does it exist?" check followed by an insert lets two concurrent retries both pass the check. Here, `ConcurrentHashMap.computeIfAbsent` provides that guarantee inside one process.

If the operation throws, no result is stored, so the client can retry with the same key.

Code: [IdempotentExecutor.java](../src/main/java/dev/felipedss/reliability/idempotency/IdempotentExecutor.java), tests: [IdempotentExecutorTest.java](../src/test/java/dev/felipedss/reliability/idempotency/IdempotentExecutorTest.java).

## When to use it

- Operations with effects that must not repeat, such as payments, orders, or emails.
- APIs whose clients retry on timeouts.
- Consumers of queues with at-least-once delivery, using a stable message or event ID as the key.

## When not to use it

- Reads, which have no effect to duplicate.
- Operations that are already idempotent, such as setting a status to a fixed value.
- Cases where the caller cannot send the same key on a retry. A new key per attempt gives no protection.

## Production notes

The in-memory map is for learning. It is lost on restart, is not shared between instances, and grows forever. In a real system:

- **Unique constraint:** store keys in a database table with a unique constraint on the key. Let the insert decide which request wins, instead of checking first. When the effect is in the same database, write the key, the effect, and the result in one transaction.
- **TTL:** expire keys after the longest period in which a client may retry, for example 24 hours. Redis can do this with `SET key value NX EX seconds`. A retry that arrives after expiration runs the operation again.
- **External effects:** a crash between calling another service and saving the result leaves the outcome unknown. Pass the idempotency key to that service too, if it supports one.
- **Requests in progress:** store a status such as `IN_PROGRESS` or `COMPLETED`, and decide what a concurrent retry receives, for example HTTP 409. Plan how to recover keys left in progress by a crash.
- **Key scope:** scope keys by client and operation, and store a hash of the request so that reusing a key with a different payload can be rejected.
