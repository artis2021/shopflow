package com.shopflow.common;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.OptimisticLockingFailureException;

import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;

/**
 * Runs a unit of work that touches optimistically-locked rows and retries it a
 * bounded number of times when a concurrent writer wins the version check.
 *
 * <p>Why optimistic rather than pessimistic locking for stock reservation:
 * product rows see heavy reads and, in the common case, low write contention per
 * individual row. Optimistic locking lets those readers and non-conflicting
 * writers proceed without holding database row locks. When two orders do race
 * for the same product, exactly one commit wins the {@code @Version} check and
 * the loser retries against fresh state. A pessimistic {@code SELECT ... FOR
 * UPDATE} would serialize every writer on the row even when there is no real
 * conflict, and it holds a lock for the whole transaction, which hurts
 * throughput and invites lock-wait timeouts under fan-out load.
 *
 * <p>Backoff is bounded and jittered: the sleep grows per attempt and adds a
 * random component so a burst of conflicting retries does not resynchronize into
 * a thundering herd on the next attempt. The retry budget is bounded so a
 * pathological hot row cannot spin forever; once exhausted the last failure
 * propagates to the caller.
 */
public final class OptimisticRetry {

    private static final Logger log = LoggerFactory.getLogger(OptimisticRetry.class);

    private OptimisticRetry() {
    }

    /** Convenience overload with no retry callback. */
    public static <T> T execute(int maxAttempts, long baseBackoffMillis, Supplier<T> work) {
        return execute(maxAttempts, baseBackoffMillis, () -> { }, work);
    }

    /**
     * Executes {@code work}, retrying on optimistic lock conflicts.
     *
     * @param maxAttempts       total attempts including the first (must be >= 1)
     * @param baseBackoffMillis base sleep between attempts; grows per retry, plus jitter
     * @param onRetry           invoked once per conflict before the next attempt (for metrics)
     * @param work              the transactional action to run; may run again, so it must be
     *                          safe to re-execute against fresh state
     * @return the value produced by {@code work}
     */
    public static <T> T execute(int maxAttempts, long baseBackoffMillis, Runnable onRetry, Supplier<T> work) {
        if (maxAttempts < 1) {
            throw new IllegalArgumentException("maxAttempts must be >= 1");
        }
        OptimisticLockingFailureException last = null;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                return work.get();
            } catch (OptimisticLockingFailureException ex) {
                last = ex;
                onRetry.run();
                log.debug("Optimistic lock conflict on attempt {}/{}", attempt, maxAttempts);
                if (attempt < maxAttempts) {
                    sleepWithJitter(baseBackoffMillis * attempt);
                }
            }
        }
        throw last;
    }

    private static void sleepWithJitter(long ceilingMillis) {
        if (ceilingMillis <= 0) {
            return;
        }
        // Full jitter: sleep a random amount in [0, ceiling] to spread out retries.
        long sleep = ThreadLocalRandom.current().nextLong(ceilingMillis + 1);
        try {
            Thread.sleep(sleep);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while backing off before retry", e);
        }
    }
}
