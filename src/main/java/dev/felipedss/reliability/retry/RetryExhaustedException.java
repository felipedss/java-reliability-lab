package dev.felipedss.reliability.retry;

/** Thrown when an operation is given up after retryable failures. The cause is the last failure. */
public final class RetryExhaustedException extends RuntimeException {

    private final int attempts;

    /**
     * Creates the exception.
     *
     * @param attempts    how many times the operation ran
     * @param lastFailure the failure of the last attempt
     */
    public RetryExhaustedException(int attempts, Throwable lastFailure) {
        super("Operation failed after " + attempts + " attempt(s)", lastFailure);
        this.attempts = attempts;
    }

    /**
     * Returns how many times the operation ran, including the first attempt.
     *
     * @return the number of attempts made
     */
    public int attempts() {
        return attempts;
    }
}
