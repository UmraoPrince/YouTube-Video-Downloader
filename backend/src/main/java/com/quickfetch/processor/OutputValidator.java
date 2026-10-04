package com.quickfetch.processor;

import com.quickfetch.config.AppProperties;
import com.quickfetch.util.SafeProcessRunner;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.File;
import java.nio.file.Files;
import java.time.Duration;
import java.util.List;

/**
 * Validates the final output file before a job is marked COMPLETED (Section 25).
 * Exit code == 0 is NOT sufficient. Checks existence, size, readability and - where
 * applicable - that ffprobe finds the expected streams.
 */
@Component
public class OutputValidator {

    private static final Logger log = LoggerFactory.getLogger(OutputValidator.class);
    private final AppProperties props;

    public OutputValidator(AppProperties props) {
        this.props = props;
    }

    /**
     * @param file produced file
     * @param expectVideo true if a video stream must be present
     * @param expectAudio true if an audio stream must be present
     * @return null if valid, otherwise a human-safe reason string
     */
    public String validate(File file, boolean expectVideo, boolean expectAudio) {
        if (file == null || !file.exists()) return "output missing";
        if (!file.isFile()) return "output not a file";
        try {
            if (Files.size(file.toPath()) <= 0) return "empty file";
            if (!Files.isReadable(file.toPath())) return "unreadable file";
        } catch (Exception e) {
            return "stat failed";
        }

        // Media probe for containers that support it.
        String ext = extensionOf(file.getName());
        if (ext.equals("mp3")) {
            // For MP3 just require non-empty + readable (already checked).
            return null;
        }
        List<String> args = List.of(
                props.ffprobeBinary(), "-v", "error",
                "-show_entries", "stream=codec_type",
                "-of", "csv=p=0",
                file.getAbsolutePath()
        );
        try {
            SafeProcessRunner.Result r = SafeProcessRunner.run(
                    args, new File(props.storageDir()), Duration.ofSeconds(60), null);
            if (r.exitCode() != 0) return "ffprobe failed";
            String streams = r.stdoutTail().toLowerCase();
            if (expectVideo && !streams.contains("video")) return "missing video stream";
            if (expectAudio && !streams.contains("audio")) return "missing audio stream";
            return null;
        } catch (Exception e) {
            log.warn("ffprobe error for {}: {}", file.getName(), e.toString());
            return "validation error";
        }
    }

    private String extensionOf(String name) {
        int i = name.lastIndexOf('.');
        return i < 0 ? "" : name.substring(i + 1).toLowerCase();
    }
}
