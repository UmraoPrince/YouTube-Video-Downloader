package com.quickfetch.extractor;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.quickfetch.config.AppProperties;
import com.quickfetch.exception.AppException;
import com.quickfetch.model.AppErrorCode;
import com.quickfetch.model.MediaFormat;
import com.quickfetch.model.Platform;
import com.quickfetch.util.SafeProcessRunner;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.File;
import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * yt-dlp backed extractor (Section 10, 17). Uses `yt-dlp -J` to fetch JSON metadata
 * without downloading media. All arguments are built as an explicit list - the URL is
 * a single argv element, never concatenated into a shell string.
 */
@Component
public class YtDlpExtractor implements MediaExtractor {

    private static final Logger log = LoggerFactory.getLogger(YtDlpExtractor.class);
    private final AppProperties props;
    private final ObjectMapper mapper = new ObjectMapper();

    public YtDlpExtractor(AppProperties props) {
        this.props = props;
    }

    @Override
    public ExtractionResult extractMetadata(URI url, Platform platform) {
        // Build argv safely. The URL is ONE argument. No user-controlled flags.
        List<String> args = new ArrayList<>(List.of(
                props.ytdlpBinary(),
                "--no-playlist",
                "--dump-single-json",   // full JSON incl. formats
                "--skip-download",
                "--no-warnings",
                "--extractor-retries", "3",
                "--user-agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36",
                url.toString()
        ));

        File tmpDir = new File(props.storageDir(), "meta");
        tmpDir.mkdirs();

        try {
            SafeProcessRunner.Result res = SafeProcessRunner.run(
                    args, tmpDir, Duration.ofSeconds(props.metadataTimeoutSeconds()), null);

            if (res.exitCode() != 0) {
                throw mapYtDlpFailure(res.stderrTail());
            }
            return parseJson(res.stdoutTail());
        } catch (SafeProcessRunner.ProcessTimeoutException e) {
            throw new AppException(AppErrorCode.CONTENT_UNAVAILABLE,
                    "Analysis timed out. Please try again.", true, e);
        } catch (AppException e) {
            throw e;
        } catch (Exception e) {
            log.error("metadata extraction failed for {}: {}", url, e.toString());
            throw new AppException(AppErrorCode.CONTENT_UNAVAILABLE,
                    "We couldn't analyze this media right now.", true, e);
        }
    }

    private AppException mapYtDlpFailure(String stderr) {
        String s = stderr == null ? "" : stderr.toLowerCase();
        if (s.contains("private") || s.contains("login") || s.contains("sign in")
                || s.contains("age") && s.contains("restrict")) {
            return new AppException(AppErrorCode.PRIVATE_CONTENT,
                    "This content requires login or is restricted.");
        }
        if (s.contains("unable to download webpage") || s.contains("http error 403")
                || s.contains("http error 404") || s.contains("not found")) {
            return new AppException(AppErrorCode.CONTENT_UNAVAILABLE,
                    "This media isn't available right now.");
        }
        // transient network / extractor hiccup -> retryable
        return new AppException(AppErrorCode.CONTENT_UNAVAILABLE,
                "We couldn't access this media right now. It may be unavailable or unsupported.",
                true);
    }

    private ExtractionResult parseJson(String json) throws Exception {
        JsonNode root = mapper.readTree(json);
        String title = text(root, "title");
        String thumbnail = text(root, "thumbnail");
        Long durationSec = null;
        if (root.hasNonNull("duration")) {
            durationSec = Math.round(root.get("duration").asDouble());
        }

        List<MediaFormat> formats = new ArrayList<>();
        JsonNode fmts = root.get("formats");
        if (fmts != null && fmts.isArray()) {
            for (JsonNode f : fmts) {
                MediaFormat mf = toFormat(f);
                if (mf != null) formats.add(mf);
            }
        }
        return new ExtractionResult(title, thumbnail, durationSec, formats);
    }

    private MediaFormat toFormat(JsonNode f) {
        boolean hasVideo = f.hasNonNull("vcodec") && !"none".equals(f.path("vcodec").asText());
        boolean hasAudio = f.hasNonNull("acodec") && !"none".equals(f.path("acodec").asText());
        Integer height = f.hasNonNull("height") ? Integer.valueOf(f.get("height").asInt()) : null;
        Integer width = f.hasNonNull("width") ? Integer.valueOf(f.get("width").asInt()) : null;
        String ext = f.hasNonNull("ext") ? f.get("ext").asText() : null;
        Long filesize = null;
        if (f.hasNonNull("filesize")) {
            filesize = f.get("filesize").asLong();
        } else if (f.hasNonNull("filesize_approx")) {
            filesize = f.get("filesize_approx").asLong();
        }
        String id = f.hasNonNull("format_id") ? f.get("format_id").asText() : null;
        String fps = f.hasNonNull("fps") ? f.get("fps").asText() : null;

        if (id == null) return null;

        MediaFormat.Builder b = MediaFormat.builder()
                .formatId(id)
                .extension(ext)
                .width(width)
                .height(height)
                .hasVideo(hasVideo)
                .hasAudio(hasAudio)
                .estimatedSize(filesize)
                .fps(fps);

        if (hasVideo && hasAudio) {
            b.type("VIDEO").quality(com.quickfetch.validation.FormatNormalizer.label(height));
        } else if (hasVideo) {
            b.type("VIDEO").quality(com.quickfetch.validation.FormatNormalizer.label(height));
        } else if (hasAudio) {
            b.type("AUDIO").quality("audio");
        } else {
            return null;
        }
        return b.build();
    }

    private String text(JsonNode n, String field) {
        return n.hasNonNull(field) ? n.get(field).asText() : null;
    }
}
