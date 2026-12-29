package com.sporty.ticketing.exception;

public class LockAcquisitionException extends RuntimeException {

    public LockAcquisitionException(String lockKey, String reason) {
        super("Could not acquire lock " + lockKey + ": " + reason);
    }

    public LockAcquisitionException(String lockKey, String reason, Throwable cause) {
        super("Could not acquire lock " + lockKey + ": " + reason, cause);
    }
}
