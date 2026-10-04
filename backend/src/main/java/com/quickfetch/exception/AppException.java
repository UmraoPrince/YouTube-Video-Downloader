package com.quickfetch.exception;

import com.quickfetch.model.AppErrorCode;

/**
 * Base controlled application exception. Carries a stable error code and a
 * human-readable message. Technical detail (cause) is logged server-side only,
 * never serialized to the client (Section 30/31).
 */
public class AppException extends RuntimeException {
    private final AppErrorCode code;
    /** Whether this failure is transient (retryable) - drives retry policy (Section 32). */
    private final boolean transientFailure;

    public AppException(AppErrorCode code, String message) {
        super(message);
        this.code = code;
        this.transientFailure = false;
    }

    public AppException(AppErrorCode code, String message, Throwable cause) {
        super(message, cause);
        this.code = code;
        this.transientFailure = false;
    }

    public AppException(AppErrorCode code, String message, boolean transientFailure) {
        super(message);
        this.code = code;
        this.transientFailure = transientFailure;
    }

    public AppException(AppErrorCode code, String message, boolean transientFailure, Throwable cause) {
        super(message, cause);
        this.code = code;
        this.transientFailure = transientFailure;
    }

    public AppErrorCode getCode() { return code; }
    public boolean isTransientFailure() { return transientFailure; }
}
