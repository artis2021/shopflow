package com.shopflow.common;

import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantLock;

/**
 * A fixed set of locks addressed by key hash. Keying a lock by hash keeps the
 * lock set bounded (no unbounded per-key map to grow or evict) while still
 * letting unrelated keys proceed in parallel. Two different keys may share a
 * stripe, which only costs a little false contention, never correctness.
 */
public final class StripedLock<K> {

    private final Lock[] stripes;

    public StripedLock(int stripeCount) {
        if (stripeCount < 1) {
            throw new IllegalArgumentException("stripeCount must be >= 1");
        }
        this.stripes = new Lock[stripeCount];
        for (int i = 0; i < stripeCount; i++) {
            stripes[i] = new ReentrantLock();
        }
    }

    public Lock lockFor(K key) {
        int index = Math.floorMod(key.hashCode(), stripes.length);
        return stripes[index];
    }
}
