package com.quickfetch.model.dto;

import com.fasterxml.jackson.annotation.JsonAlias;

/** Feedback payload (Section 35). Never blocks the download. */
public class FeedbackRequest {
    private String jobId;
    private Integer rating;       // 1..5 for success, or a category code for failure
    private String category;      // EXPERIENCE | PERFORMANCE | FAILURE_DOWNLOAD | ... 
    @JsonAlias("comment")
    private String message;

    public String getJobId() { return jobId; }
    public void setJobId(String jobId) { this.jobId = jobId; }
    public Integer getRating() { return rating; }
    public void setRating(Integer rating) { this.rating = rating; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }
}
