package com.quickfetch.model.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.quickfetch.model.DownloadJob;
import com.quickfetch.model.JobStatus;

/** Status payload polled by the frontend (Section 20). Only safe fields are exposed. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public class DownloadStatusResponse {
    private String jobId;
    private JobStatus status;
    private int progress;          // -1 => indeterminate ("Processing...")
    private String speed;          // human readable, e.g. "4.2 MB/s" (null if unknown)
    private Long downloaded;       // bytes
    private Long total;            // bytes
    private Long etaSeconds;
    private String stage;
    private Boolean fileReady;     // true when a validated output exists to fetch
    private String errorCode;      // present when FAILED

    public static DownloadStatusResponse from(DownloadJob j) {
        DownloadStatusResponse r = new DownloadStatusResponse();
        r.jobId = j.getJobId();
        r.status = j.getStatus();
        r.progress = j.getProgressPercent();
        r.downloaded = j.getTotalBytes() > 0 || j.getDownloadedBytes() > 0 ? j.getDownloadedBytes() : null;
        r.total = j.getTotalBytes() > 0 ? j.getTotalBytes() : null;
        r.etaSeconds = j.getEtaSeconds();
        r.stage = j.getStage();
        r.fileReady = j.getStatus() == JobStatus.COMPLETED && j.getOutputFile() != null;
        r.errorCode = j.getErrorCode();
        if (j.getSpeedBytesPerSec() > 0) {
            r.speed = formatSpeed(j.getSpeedBytesPerSec());
        }
        return r;
    }

    public static String formatSpeed(double bps) {
        if (bps >= 1_000_000) return String.format("%.1f MB/s", bps / 1_000_000.0);
        if (bps >= 1_000) return String.format("%.1f KB/s", bps / 1_000.0);
        return String.format("%.0f B/s", bps);
    }

    public String getJobId() { return jobId; }
    public JobStatus getStatus() { return status; }
    public int getProgress() { return progress; }
    public String getSpeed() { return speed; }
    public Long getDownloaded() { return downloaded; }
    public Long getTotal() { return total; }
    public Long getEtaSeconds() { return etaSeconds; }
    public String getStage() { return stage; }
    public Boolean getFileReady() { return fileReady; }
    public String getErrorCode() { return errorCode; }
}
