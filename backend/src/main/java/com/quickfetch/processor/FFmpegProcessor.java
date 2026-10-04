package com.quickfetch.processor;

import com.quickfetch.config.AppProperties;
import com.quickfetch.exception.AppException;
import com.quickfetch.model.AppErrorCode;
import com.quickfetch.util.SafeProcessRunner;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.File;
import java.time.Duration;
import java.util.List;

/**
 * FFmpeg-backed processor (Section 26). Prefers stream copy (-c copy) for merges/remuxes
 * to avoid expensive re-encoding; only transcodes when the container truly requires it.
 */
@Component
public class FFmpegProcessor implements MediaProcessor {

    private static final Logger log = LoggerFactory.getLogger(FFmpegProcessor.class);
    private final AppProperties props;

    public FFmpegProcessor(AppProperties props) {
        this.props = props;
    }

    @Override
    public boolean mergeStreams(File videoFile, File audioFile, File outputFile) {
        // Stream copy: no re-encode. Fast path.
        List<String> args = List.of(
                props.ffmpegBinary(), "-y",
                "-i", videoFile.getAbsolutePath(),
                "-i", audioFile.getAbsolutePath(),
                "-map", "0:v:0", "-map", "1:a:0",
                "-c", "copy",
                outputFile.getAbsolutePath()
        );
        return runFfmpeg(args, "merge");
    }

    @Override
    public boolean extractAudioToMp3(File sourceFile, File outputFile) {
        List<String> args = List.of(
                props.ffmpegBinary(), "-y",
                "-i", sourceFile.getAbsolutePath(),
                "-vn",                 // drop video
                "-acodec", "libmp3lame",
                "-q:a", "2",           // VBR ~192kbps
                outputFile.getAbsolutePath()
        );
        return runFfmpeg(args, "extract-audio");
    }

    @Override
    public boolean convertToFile(File inputFile, String targetContainer, File outputFile) {
        // Remux with stream copy first (fast). If that fails due to codec/container mismatch,
        // fall back to a targeted transcode.
        List<String> remux = List.of(
                props.ffmpegBinary(), "-y",
                "-i", inputFile.getAbsolutePath(),
                "-c", "copy",
                outputFile.getAbsolutePath()
        );
        if (runFfmpegQuiet(remux)) {
            return true;
        }
        log.info("stream-copy remux failed for {} -> {}; falling back to transcode",
                inputFile.getName(), targetContainer);
        List<String> transcode = List.of(
                props.ffmpegBinary(), "-y",
                "-i", inputFile.getAbsolutePath(),
                "-c:v", "libx264", "-preset", "veryfast", "-crf", "23",
                "-c:a", "aac", "-b:a", "192k",
                outputFile.getAbsolutePath()
        );
        return runFfmpeg(transcode, "convert-" + targetContainer);
    }

    private boolean runFfmpeg(List<String> args, String stage) {
        try {
            SafeProcessRunner.Result r = SafeProcessRunner.run(
                    args, new File(props.storageDir()), Duration.ofSeconds(props.processTimeoutSeconds()), null);
            if (r.exitCode() != 0) {
                log.error("ffmpeg {} failed exit={} stderr={}", stage, r.exitCode(), tail(r.stderrTail()));
                throw new AppException(AppErrorCode.PROCESSING_FAILED,
                        "Media processing failed. Please try again.");
            }
            return true;
        } catch (SafeProcessRunner.ProcessTimeoutException e) {
            throw new AppException(AppErrorCode.PROCESSING_FAILED,
                    "Media processing timed out.", false, e);
        } catch (AppException e) {
            throw e;
        } catch (Exception e) {
            log.error("ffmpeg {} error: {}", stage, e.toString());
            throw new AppException(AppErrorCode.PROCESSING_FAILED,
                    "Media processing failed. Please try again.", false, e);
        }
    }

    /** Like runFfmpeg but returns false instead of throwing (for fallback logic). */
    private boolean runFfmpegQuiet(List<String> args) {
        try {
            SafeProcessRunner.Result r = SafeProcessRunner.run(
                    args, new File(props.storageDir()), Duration.ofSeconds(props.processTimeoutSeconds()), null);
            return r.exitCode() == 0;
        } catch (Exception e) {
            return false;
        }
    }

    private String tail(String s) {
        if (s == null) return "";
        return s.length() > 500 ? s.substring(s.length() - 500) : s;
    }
}
