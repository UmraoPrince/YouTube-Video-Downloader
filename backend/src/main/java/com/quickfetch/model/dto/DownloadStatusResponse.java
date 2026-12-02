package com.quickfetch.model.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.quickfetch.model.AppErrorCode;
import com.quickfetch.model.DownloadJob;
import com.quickfetch.model.JobStatus;

/** Status payload polled by the frontend (Section 20). Only safe fields are exposed. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public class DownloadStatusResponse {
    private String jobId;
    private JobStatus status;
    private int progress;          // -1 => indeterminate ("Processing...")
    private int progressPercent;   // alias expected by frontend/mobile clients
    private String speed;          // human readable, e.g. "4.2 MB/s" (null if unknown)
    private Double speedBytesPerSec;
    private Long downloaded;       // bytes
    private Long downloadedBytes;
    private Long total;            // bytes
    private Long totalBytes;
    private Long etaSeconds;
    private String stage;
    private Boolean fileReady;     // true when a validated output exists to fetch
    private Boolean downloadable;
    private String outputFilename;
    private String errorCode;      // present when FAILED
    private String errorMessage;

    public static DownloadStatusResponse from(DownloadJob j) {
        DownloadStatusResponse r = new DownloadStatusResponse();
        r.jobId = j.getJobId();
        r.status = j.getStatus();
        r.progress = j.getProgressPercent();
        r.progressPercent = j.getProgressPercent();
        Long dl = j.getTotalBytes() > 0 || j.getDownloadedBytes() > 0 ? j.getDownloadedBytes() : null;
        Long tot = j.getTotalBytes() > 0 ? j.getTotalBytes() : null;
        r.downloaded = dl;
        r.downloadedBytes = dl;
        r.total = tot;
        r.totalBytes = tot;
        r.etaSeconds = j.getEtaSeconds();
        r.stage = j.getStage();
        boolean ready = j.getStatus() == JobStatus.COMPLETED && j.getOutputFile() != null;
        r.fileReady = ready;
        r.downloadable = ready;
        r.outputFilename = j.getOutputFilename();
        r.errorCode = j.getErrorCode();
        if (j.getStatus() == JobStatus.FAILED) {
            r.errorMessage = friendlyMessage(j.getErrorCode());
        }
        if (j.getSpeedBytesPerSec() > 0) {
            r.speed = formatSpeed(j.getSpeedBytesPerSec());
            r.speedBytesPerSec = j.getSpeedBytesPerSec();
        }
        return r;
    }

    private static String friendlyMessage(String code) {
        if (AppErrorCode.DOWNLOAD_FAILED.code().equals(code)) {
            return "Download failed. The content may be unavailable.";
        }
        if (AppErrorCode.PROCESSING_FAILED.code().equals(code)) {
            return "Processing failed. Please try again.";
        }
        if (AppErrorCode.FILE_VALIDATION_FAILED.code().equals(code)) {
            return "The generated file couldn't be verified. Please try again.";
        }
        if (AppErrorCode.CANCELLED.code().equals(code)) {
            return "Download cancelled.";
        }
        return "Something went wrong. Please try again.";
    }

    public static String formatSpeed(double bps) {
        if (bps >= 1_000_000) return String.format("%.1f MB/s", bps / 1_000_000.0);
        if (bps >= 1_000) return String.format("%.1f KB/s", bps / 1_000.0);
        return String.format("%.0f B/s", bps);
    }

    public String getJobId() { return jobId; }
    public JobStatus getStatus() { return status; }
    public int getProgress() { return progress; }
    public int getProgressPercent() { return progressPercent; }
    public String getSpeed() { return speed; }
    public Double getSpeedBytesPerSec() { return speedBytesPerSec; }
    public Long getDownloaded() { return downloaded; }
    public Long getDownloadedBytes() { return downloadedBytes; }
    public Long getTotal() { return total; }
    public Long getTotalBytes() { return totalBytes; }
    public Long getEtaSeconds() { return etaSeconds; }
    public String getStage() { return stage; }
    public Boolean getFileReady() { return fileReady; }
    public Boolean getDownloadable() { return downloadable; }
    public String getOutputFilename() { return outputFilename; }
    public String getErrorCode() { return errorCode; }
    public String getErrorMessage() { return errorMessage; }
}
