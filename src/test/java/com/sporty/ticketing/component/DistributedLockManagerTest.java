package com.sporty.ticketing.component;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;

import com.sporty.ticketing.exception.LockAcquisitionException;

@ExtendWith(MockitoExtension.class)
class DistributedLockManagerTest {

    private static final String LOCK_PREFIX = "test:lock:";
    private static final String LOCK_ID = "resource-123";

    @Mock
    private RedissonClient redissonClient;
    @Mock
    private RLock lock;

    private DistributedLockManager lockManager;

    @BeforeEach
    void setUp() {
        lockManager = new DistributedLockManager(redissonClient, LOCK_PREFIX, Duration.ofSeconds(1));
        when(redissonClient.getLock(LOCK_PREFIX + LOCK_ID)).thenReturn(lock);
    }

    @Test
    void executesActionWithConfiguredPrefixAndUnlocks() throws InterruptedException {
        when(lock.tryLock(anyLong(), eq(TimeUnit.MILLISECONDS))).thenReturn(true);
        when(lock.isHeldByCurrentThread()).thenReturn(true);

        String result = lockManager.executeWithLock(LOCK_ID, () -> "done");

        assertThat(result).isEqualTo("done");
        verify(redissonClient).getLock(LOCK_PREFIX + LOCK_ID);
        verify(lock).unlock();
    }

    @Test
    void unlocksWhenActionFails() throws InterruptedException {
        when(lock.tryLock(anyLong(), eq(TimeUnit.MILLISECONDS))).thenReturn(true);
        when(lock.isHeldByCurrentThread()).thenReturn(true);

        assertThatThrownBy(() -> lockManager.executeWithLock(LOCK_ID, () -> {
            throw new IllegalStateException("failure");
        })).isInstanceOf(IllegalStateException.class);

        verify(lock).unlock();
    }

    @Test
    void failsWhenLockTimesOut() throws InterruptedException {
        when(lock.tryLock(anyLong(), eq(TimeUnit.MILLISECONDS))).thenReturn(false);

        assertThatThrownBy(() -> lockManager.executeWithLock(LOCK_ID, () -> "unreachable"))
                .isInstanceOf(LockAcquisitionException.class)
                .hasMessageContaining(LOCK_PREFIX + LOCK_ID)
                .hasMessageContaining("timed out");

        verify(lock, never()).unlock();
    }

    @Test
    void restoresInterruptFlag() throws InterruptedException {
        when(lock.tryLock(anyLong(), eq(TimeUnit.MILLISECONDS))).thenThrow(new InterruptedException("interrupted"));

        assertThatThrownBy(() -> lockManager.executeWithLock(LOCK_ID, () -> "unreachable"))
                .isInstanceOf(LockAcquisitionException.class);
        assertThat(Thread.interrupted()).isTrue();
    }

    @Test
    void skipsUnlockWhenOwnershipWasLost() throws InterruptedException {
        when(lock.tryLock(anyLong(), eq(TimeUnit.MILLISECONDS))).thenReturn(true);
        when(lock.isHeldByCurrentThread()).thenReturn(false);

        String result = lockManager.executeWithLock(LOCK_ID, () -> "done");

        assertThat(result).isEqualTo("done");
        verify(lock, never()).unlock();
    }
}
