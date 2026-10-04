package com.quickfetch.model;

import java.util.EnumMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

/**
 * A download job. Holds mutable runtime progress guarded by synchronization,
 * plus a controlled state machine so invalid transitions are impossible
 * (Sections 18, 64).
 */
public class DownloadJob {

    /** Allowed transitions. Any transition not listed here is rejected. */
    private static final Map<JobStatus, Set<JobStatus>> TRANSITIONS = new EnumMap<>(JobStatus.class);
    static {
        TRANSITIONS.put(JobStatus.QUEUED,      Set.of(JobStatus.DOWNLOADING, JobStatus.CANCELLED, JobStatus.FAILED));
        TRANSITIONS.put(JobStatus.DOWNLOADING, Set.of(JobStatus.PROCESSING, JobStatus.COMPLETED, JobStatus.CANCELLED, JobStatus.FAILED));
        TRANSITIONS.put(JobStatus.PROCESSING,  Set.of(JobStatus.COMPLETED, JobStatus.CANCELLED, JobStatus.FAILED));
        // Terminal states: no outgoing transitions except expiry of retained files.
        TRANSITIONS.put(JobStatus.COMPLETED,   Set.of(JobStatus.EXPIRED));
        TRANSITIONS.put(JobStatus.FAILED,      Set.of());
        TRANSITIONS.put(JobStatus.CANCELLED,   Set.of());
        TRANSITIONS.put(JobStatus.EXPIRED,     Set.of());
    }

    public static boolean isValidTransition(JobStatus from, JobStatus to) {
        return TRANSITIONS.getOrDefault(from, Set.of()).contains(to);
    }

    private final String jobId;                 // "JOB-" + uuid
    private final String mediaId;               // links to MediaInfo
    private final String formatId;              // normalized format chosen
    private final String clientKey;             // IP-based for anonymous MVP
    private final long createdAtEpochMs;

    private final AtomicReference<JobStatus> status = new AtomicReference<>(JobStatus.QUEUED);
    private volatile int progressPercent = 0;   // -1 means indeterminate
    private volatile long downloadedBytes = 0;
    private volatile long totalBytes = 0;
    private volatile double speedBytesPerSec = 0;
    private volatile Long etaSeconds;           // null if unknown
    private volatile String stage = "queued";   // human-readable current stage
    private volatile String outputFile;         // server-side path (NEVER exposed to client)
    private volatile String outputFilename;     // sanitized filename for Content-Disposition
    private volatile String errorCode;          // set on FAILED
    private volatile long updatedAtEpochMs = System.currentTimeMillis();

    public DownloadJob(String jobId, String mediaId, String formatId, String clientKey) {
        this.jobId = jobId;
        this.mediaId = mediaId;
        this.formatId = formatId;
        this.clientKey = clientKey;
        this.createdAtEpochMs = System.currentTimeMillis();
    }

    /** Attempt a guarded state transition. Returns false (and does NOT change state) if invalid. */
    public synchronized boolean transitionTo(JobStatus next) {
        JobStatus cur = status.get();
        if (!isValidTransition(cur, next)) {
            return false;
        }
        status.set(next);
        updatedAtEpochMs = System.currentTimeMillis();
        return true;
    }

    public void touch() { this.updatedAtEpochMs = System.currentTimeMillis(); }

    // --- getters / setters (progress fields are volatile; safe for cross-thread reads) ---
    public String getJobId() { return jobId; }
    public String getMediaId() { return mediaId; }
    public String getFormatId() { return formatId; }
    public String getClientKey() { return clientKey; }
    public long getCreatedAtEpochMs() { return createdAtEpochMs; }
    public JobStatus getStatus() { return status.get(); }
    public int getProgressPercent() { return progressPercent; }
    public void setProgressPercent(int v) { this.progressPercent = Math.max(-1, Math.min(100, v)); }
    public long getDownloadedBytes() { return downloadedBytes; }
    public void setDownloadedBytes(long v) { this.downloadedBytes = v; }
    public long getTotalBytes() { return totalBytes; }
    public void setTotalBytes(long v) { this.totalBytes = v; }
    public double getSpeedBytesPerSec() { return speedBytesPerSec; }
    public void setSpeedBytesPerSec(double v) { this.speedBytesPerSec = v; }
    public Long getEtaSeconds() { return etaSeconds; }
    public void setEtaSeconds(Long v) { this.etaSeconds = v; }
    public String getStage() { return stage; }
    public void setStage(String s) { this.stage = s; }
    public String getOutputFile() { return outputFile; }
    public void setOutputFile(String f) { this.outputFile = f; }
    public String getOutputFilename() { return outputFilename; }
    public void setOutputFilename(String f) { this.outputFilename = f; }
    public String getErrorCode() { return errorCode; }
    public void setErrorCode(String c) { this.errorCode = c; }
    public long getUpdatedAtEpochMs() { return updatedAtEpochMs; }
}
