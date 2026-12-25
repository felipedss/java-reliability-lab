package dev.felipedss.reliability.retry;

import java.time.Duration;

/** Waits between attempts. Tests can replace it to avoid really sleeping. */
@FunctionalInterface
public interface Sleeper {

    /**
     * Waits for the given duration.
     *
     * @param duration how long to wait
     */
    void sleep(Duration duration);

    /**
     * Returns a sleeper based on {@link Thread#sleep(Duration)}.
     *
     * <p>If the thread is interrupted, it returns early with the interrupt flag restored.
     *
     * @return the default sleeper
     */
    static Sleeper threadSleep() {
        return duration -> {
            try {
                Thread.sleep(duration);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        };
    }
}
