package com.quickfetch.model.dto;

/**
 * Frontend-supplied download request. NOTE: every field is treated as untrusted input.
 * The backend re-validates mediaId, formatId, quality and container against its own
 * server-side records (Sections 15, 16). Never executed directly.
 */
public class CreateDownloadRequest {
    private String mediaId;
    private String formatId;
    private Integer quality;      // requested height, e.g. 480 - verified, not trusted
    private String container;     // "mp4" | "mp3"

    public String getMediaId() { return mediaId; }
    public void setMediaId(String mediaId) { this.mediaId = mediaId; }
    public String getFormatId() { return formatId; }
    public void setFormatId(String formatId) { this.formatId = formatId; }
    public Integer getQuality() { return quality; }
    public void setQuality(Integer quality) { this.quality = quality; }
    public String getContainer() { return container; }
    public void setContainer(String container) { this.container = container; }
}
