package com.sporty.ticketing.component;

import java.time.Duration;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.sporty.ticketing.exception.LockAcquisitionException;

@Component
public class DistributedLockManager {

    private static final Logger log = LoggerFactory.getLogger(DistributedLockManager.class);

    private final RedissonClient redissonClient;
    private final String lockPrefix;
    private final Duration waitTime;

    public DistributedLockManager(
            RedissonClient redissonClient,
            @Value("${app.lock.prefix}") String lockPrefix,
            @Value("${app.lock.wait-time:3s}") Duration waitTime
    ) {
        this.redissonClient = redissonClient;
        this.lockPrefix = lockPrefix;
        this.waitTime = waitTime;
    }

    public <T> T executeWithLock(String lockId, Supplier<T> action) {
        String lockKey = lockPrefix + lockId;
        RLock lock = redissonClient.getLock(lockKey);
        boolean acquired;
        try {
            // No leaseTime: Redisson's watchdog renews the lock while this owner is alive.
            acquired = lock.tryLock(waitTime.toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new LockAcquisitionException(lockKey, "interrupted while waiting", exception);
        }

        if (!acquired) {
            throw new LockAcquisitionException(lockKey, "timed out after " + waitTime);
        }

        try {
            return action.get();
        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            } else {
                // Ownership can disappear after a renewal failure/lease expiry or explicit release.
                // Calling unlock() now would fail and could mask the action's original result.
                log.warn("Lock {} was lost or released before cleanup; skipping unlock", lockKey);
            }
        }
    }
}
