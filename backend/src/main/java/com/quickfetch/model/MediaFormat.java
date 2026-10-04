package com.quickfetch.model;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Normalized internal representation of one downloadable format (Section 11).
 * The frontend never sees raw yt-dlp output - only this shape.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public class MediaFormat {
    private String formatId;     // normalized id, e.g. "137+140" or a single stream id
    private String type;          // VIDEO | AUDIO
    private String extension;     // mp4, m4a, mp3, webm ...
    private Integer width;        // null for audio-only
    private Integer height;       // null for audio-only
    private String quality;       // normalized label: "480p", "720p", "audio" ...
    private boolean hasVideo;
    private boolean hasAudio;
    private Long estimatedSize;   // bytes, if known
    private boolean premium;      // computed by access policy at analysis time
    private String fps;           // optional

    public MediaFormat() {}

    public static Builder builder() { return new Builder(); }

    public static class Builder {
        private final MediaFormat f = new MediaFormat();
        public Builder formatId(String v) { f.formatId = v; return this; }
        public Builder type(String v) { f.type = v; return this; }
        public Builder extension(String v) { f.extension = v; return this; }
        public Builder width(Integer v) { f.width = v; return this; }
        public Builder height(Integer v) { f.height = v; return this; }
        public Builder quality(String v) { f.quality = v; return this; }
        public Builder hasVideo(boolean v) { f.hasVideo = v; return this; }
        public Builder hasAudio(boolean v) { f.hasAudio = v; return this; }
        public Builder estimatedSize(Long v) { f.estimatedSize = v; return this; }
        public Builder premium(boolean v) { f.premium = v; return this; }
        public Builder fps(String v) { f.fps = v; return this; }
        public MediaFormat build() { return f; }
    }

    public String getFormatId() { return formatId; }
    public void setFormatId(String formatId) { this.formatId = formatId; }
    public String getType() { return type; }
    public void setType(String type) { this.type = type; }
    public String getExtension() { return extension; }
    public void setExtension(String extension) { this.extension = extension; }
    public Integer getWidth() { return width; }
    public void setWidth(Integer width) { this.width = width; }
    public Integer getHeight() { return height; }
    public void setHeight(Integer height) { this.height = height; }
    public String getQuality() { return quality; }
    public void setQuality(String quality) { this.quality = quality; }
    public boolean isHasVideo() { return hasVideo; }
    public void setHasVideo(boolean hasVideo) { this.hasVideo = hasVideo; }
    public boolean isHasAudio() { return hasAudio; }
    public void setHasAudio(boolean hasAudio) { this.hasAudio = hasAudio; }
    public Long getEstimatedSize() { return estimatedSize; }
    public void setEstimatedSize(Long estimatedSize) { this.estimatedSize = estimatedSize; }
    public boolean isPremium() { return premium; }
    public void setPremium(boolean premium) { this.premium = premium; }
    public String getFps() { return fps; }
    public void setFps(String fps) { this.fps = fps; }
}
