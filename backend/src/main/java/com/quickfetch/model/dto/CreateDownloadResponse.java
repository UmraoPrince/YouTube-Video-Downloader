package com.quickfetch.model.dto;

/** Response after a download job is accepted and queued. */
public class CreateDownloadResponse {
    private String jobId;
    private String status;

    public CreateDownloadResponse(String jobId, String status) {
        this.jobId = jobId;
        this.status = status;
    }

    public String getJobId() { return jobId; }
    public String getStatus() { return status; }
}
