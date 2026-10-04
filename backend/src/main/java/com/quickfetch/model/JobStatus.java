package com.quickfetch.model;

/** Lifecycle states of a download job (Section 18). */
public enum JobStatus {
    QUEUED,
    DOWNLOADING,
    PROCESSING,
    COMPLETED,
    FAILED,
    CANCELLED,
    EXPIRED
}
