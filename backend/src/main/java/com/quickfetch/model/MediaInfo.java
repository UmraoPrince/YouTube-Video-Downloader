package com.quickfetch.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

/** Normalized metadata returned by the analyze operation (Section 10). */
@JsonInclude(JsonInclude.Include.NON_NULL)
public class MediaInfo {
    private String mediaId;       // server-assigned opaque id, e.g. "M-<uuid>"
    private String platform;      // YOUTUBE | INSTAGRAM | FACEBOOK | OTHER_SUPPORTED
    private String title;
    private String thumbnail;
    private Long duration;        // seconds
    private List<MediaFormat> formats;
    private long createdAtEpochMs;
    /** Server-side only: the analyzed source URL, used by the extractor. Never sent to clients. */
    @JsonIgnore
    private String sourceUrl;

    public MediaInfo() {}

    public String getMediaId() { return mediaId; }
    public void setMediaId(String mediaId) { this.mediaId = mediaId; }
    public String getPlatform() { return platform; }
    public void setPlatform(String platform) { this.platform = platform; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getThumbnail() { return thumbnail; }
    public void setThumbnail(String thumbnail) { this.thumbnail = thumbnail; }
    public Long getDuration() { return duration; }
    public void setDuration(Long duration) { this.duration = duration; }
    public List<MediaFormat> getFormats() { return formats; }
    public void setFormats(List<MediaFormat> formats) { this.formats = formats; }
    public long getCreatedAtEpochMs() { return createdAtEpochMs; }
    public void setCreatedAtEpochMs(long createdAtEpochMs) { this.createdAtEpochMs = createdAtEpochMs; }
    @JsonIgnore
    public String getSourceUrl() { return sourceUrl; }
    public void setSourceUrl(String sourceUrl) { this.sourceUrl = sourceUrl; }
}
