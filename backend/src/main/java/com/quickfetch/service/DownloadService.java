package com.quickfetch.service;

import com.quickfetch.config.AppProperties;
import com.quickfetch.exception.AppException;
import com.quickfetch.extractor.YtDlpExtractor;
import com.quickfetch.model.*;
import com.quickfetch.policy.DownloadPolicy;
import com.quickfetch.policy.MediaAccessPolicy;
import com.quickfetch.processor.MediaProcessor;
import com.quickfetch.processor.OutputValidator;
import com.quickfetch.repository.JobRepository;
import com.quickfetch.repository.MediaRepository;
import com.quickfetch.util.SafeProcessRunner;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;

import java.io.File;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Owns the download job lifecycle: server-side re-validation of the selection,
 * access-policy enforcement, queueing to a bounded worker pool, running yt-dlp +
 * FFmpeg safely, real progress tracking, output validation, streaming-ready state,
 * cancellation and cleanup (Sections 15-26, 43-47).
 */
@Service
public class DownloadService {

    private static final Logger log = LoggerFactory.getLogger(DownloadService.class);

    // Parse yt-dlp progress lines like:  [download]  42.5% of ~ 10.00MiB at  2.50MiB/s ETA 00:04
    private static final Pattern YT_PROGRESS = Pattern.compile(
            "\\[download\\]\\s+([0-9]+(?:\\.[0-9]+)?)%\\s+of\\s+(?:~\\s*)?([0-9]*\\.?[0-9]+)([KMGT]?i?B)?\\s+at\\s+([0-9]*\\.?[0-9]+)([KMGT]?i?B)/s(?:\\s+ETA\\s+([0-9:]+))?");

    private final AppProperties props;
    private final MediaRepository mediaRepo;
    private final JobRepository jobRepo;
    private final MediaAccessPolicy accessPolicy;
    private final DownloadPolicy downloadPolicy;
    private final MediaProcessor processor;
    private final OutputValidator validator;

    private ExecutorService workers;

    public DownloadService(AppProperties props, MediaRepository mediaRepo, JobRepository jobRepo,
                           MediaAccessPolicy accessPolicy, DownloadPolicy downloadPolicy,
                           MediaProcessor processor, OutputValidator validator) {
        this.props = props;
        this.mediaRepo = mediaRepo;
        this.jobRepo = jobRepo;
        this.accessPolicy = accessPolicy;
        this.downloadPolicy = downloadPolicy;
        this.processor = processor;
        this.validator = validator;
    }

    @PostConstruct
    void init() {
        int n = Math.max(1, props.maxConcurrentWorkers());
        int cap = Math.max(1, props.queueCapacity());
        workers = new ThreadPoolExecutor(
                n, n, 0L, TimeUnit.MILLISECONDS,
                new LinkedBlockingQueue<>(cap),
                r -> {
                    Thread t = new Thread(r, "qf-worker");
                    t.setDaemon(true);
                    return t;
                });
        log.info("worker pool started with {} workers (queue capacity {})", n, cap);
    }

    @PreDestroy
    void shutdown() {
        if (workers != null) {
            workers.shutdownNow();
        }
    }

    /** Create and enqueue a download job after full server-side validation. */
    public DownloadJob create(String rawMediaId, String rawFormatId, Integer requestedQuality,
                              String container, String clientKey) {
        // 1. media must exist
        MediaInfo media = mediaRepo.findById(rawMediaId);
        if (media == null) {
            throw new AppException(AppErrorCode.FORMAT_UNAVAILABLE, "This media is no longer available. Please analyze again.");
        }

        // 2. format must exist AND belong to this media (never trust the client's formatId)
        MediaFormat chosen = media.getFormats().stream()
                .filter(f -> f.getFormatId().equals(rawFormatId))
                .findFirst()
                .orElse(null);
        if (chosen == null) {
            throw new AppException(AppErrorCode.FORMAT_UNAVAILABLE, "That format isn't available for this media.");
        }

        // 3. requested quality must match the actual format height (tamper protection, Section 16)
        if (requestedQuality != null && chosen.getHeight() != null
                && !requestedQuality.equals(chosen.getHeight())) {
            throw new AppException(AppErrorCode.FORMAT_UNAVAILABLE, "Requested quality doesn't match an available format.");
        }

        // 4. container sanity
        String cont = normalizeContainer(container, chosen);
        if (cont == null) {
            throw new AppException(AppErrorCode.FORMAT_UNAVAILABLE, "Unsupported container.");
        }

        // 5. access policy - authoritative premium gate (Section 13/14)
        AccessLevel level = AccessLevel.FREE;
        if ("VIDEO".equalsIgnoreCase(chosen.getType()) && chosen.getHeight() != null
                && !accessPolicy.isAllowed(chosen.getHeight(), level)) {
            throw new AppException(AppErrorCode.PREMIUM_REQUIRED,
                    chosen.getHeight() + "p and higher require Premium.");
        }

        // 6. concurrency / duplicate guard (Section 21/22)
        downloadPolicy.assertConcurrencyAllowed(clientKey);

        // 7. create job
        String jobId = "JOB-" + UUID.randomUUID();
        DownloadJob job = new DownloadJob(jobId, media.getMediaId(), chosen.getFormatId(), clientKey);
        jobRepo.save(job);
        log.info("[{}] CREATED media={} format={} container={}", jobId, media.getMediaId(), chosen.getFormatId(), cont);

        // 8. enqueue
        try {
            workers.submit(() -> runJob(job, media, chosen, cont));
        } catch (RejectedExecutionException e) {
            job.transitionTo(JobStatus.FAILED);
            job.setErrorCode(AppErrorCode.SERVER_BUSY.code());
            throw new AppException(AppErrorCode.SERVER_BUSY, "Server is busy. Please try again shortly.");
        }
        return job;
    }

    private void runJob(DownloadJob job, MediaInfo media, MediaFormat chosen, String container) {
        Path jobDir = Path.of(props.storageDir(), "jobs", job.getJobId());
        File dir = jobDir.toFile();
        dir.mkdirs();
        Process process = null;
        try {
            // ---- DOWNLOADING stage ----
            if (!job.transitionTo(JobStatus.DOWNLOADING)) {
                log.warn("[{}] invalid transition to DOWNLOADING", job.getJobId());
                return;
            }
            job.setStage("downloading");
            job.setProgressPercent(-1); // indeterminate until we have numbers

            String targetExt = "mp3".equals(container) ? "m4a" : "mp4"; // intermediate before optional mp3
            File outBase = new File(dir, "output." + targetExt);

            List<String> args = buildYtDlpArgs(media, chosen, container, outBase);
            log.info("[{}] DOWNLOAD_STARTED", job.getJobId());
            process = SafeProcessRunner.start(args, dir, (isOut, line) -> onProgressLine(job, line));

            waitForOrCancelled(process, job);
            int code = process.exitValue();
            if (code != 0) {
                failJob(job, AppErrorCode.DOWNLOAD_FAILED, "Download failed. The content may be unavailable.");
                return;
            }

            // ---- PROCESSING stage (merge/transcode if needed) ----
            if (!job.transitionTo(JobStatus.PROCESSING)) {
                log.warn("[{}] invalid transition to PROCESSING", job.getJobId());
                return;
            }
            job.setStage("processing");
            job.setProgressPercent(-1);

            File finalFile = postProcess(job, dir, outBase, chosen, container);
            if (finalFile == null) {
                failJob(job, AppErrorCode.PROCESSING_FAILED, "Processing failed. Please try again.");
                return;
            }

            // ---- OUTPUT VALIDATION (Section 25) ----
            boolean expectVideo = "VIDEO".equalsIgnoreCase(chosen.getType());
            boolean expectAudio = true;
            String problem = validator.validate(finalFile, expectVideo, expectAudio);
            if (problem != null) {
                log.error("[{}] output validation failed: {}", job.getJobId(), problem);
                failJob(job, AppErrorCode.FILE_VALIDATION_FAILED, "The generated file couldn't be verified. Please try again.");
                return;
            }

            // size cap check
            if (finalFile.length() > props.maxFileSizeBytes()) {
                failJob(job, AppErrorCode.FILE_VALIDATION_FAILED, "This file is too large.");
                return;
            }

            job.setOutputFile(finalFile.getAbsolutePath());
            job.setOutputFilename(sanitizeFilename(media.getTitle()) + "." + finalExtension(container));
            if (!job.transitionTo(JobStatus.COMPLETED)) {
                log.warn("[{}] invalid transition to COMPLETED", job.getJobId());
                return;
            }
            job.setStage("ready");
            job.setProgressPercent(100);
            log.info("[{}] COMPLETED size={}", job.getJobId(), finalFile.length());

        } catch (AppException e) {
            if (e.getCode() != AppErrorCode.CANCELLED) {
                failJob(job, e.getCode(), e.getMessage());
            }
        } catch (Exception e) {
            log.error("[{}] unexpected error", job.getJobId(), e);
            failJob(job, AppErrorCode.DOWNLOAD_FAILED, "Something went wrong. Please try again.");
        } finally {
            // Ensure no orphaned process (Section 45/46)
            if (process != null && process.isAlive()) {
                SafeProcessRunner.destroyTree(process);
            }
        }
    }

    /** Build yt-dlp argv safely. URL is a single arg; format id validated as alphanumeric+digits. */
    private List<String> buildYtDlpArgs(MediaInfo media, MediaFormat chosen, String container, File outFile) {
        String sourceUrl = resolveSourceUrl(media);
        if (sourceUrl == null || sourceUrl.isBlank()) {
            throw new AppException(AppErrorCode.FORMAT_UNAVAILABLE, "Source URL expired. Please analyze again.");
        }

        List<String> args = new java.util.ArrayList<>();
        args.add(props.ytdlpBinary());
        if (props.ffmpegBinary() != null && !props.ffmpegBinary().isBlank()) {
            File f = new File(props.ffmpegBinary());
            String loc = (f.isFile() && f.getParent() != null) ? f.getParent() : f.getAbsolutePath();
            args.add("--ffmpeg-location");
            args.add(loc);
        }
        File cacheDir = new File(props.storageDir(), "ytdlp-cache");
        cacheDir.mkdirs();

        args.add("--no-playlist");
        args.add("--concurrent-fragments");
        args.add("4");
        args.add("--socket-timeout");
        args.add("15");
        args.add("--cache-dir");
        args.add(cacheDir.getAbsolutePath());
        if (Platform.YOUTUBE.name().equalsIgnoreCase(media.getPlatform())) {
            args.add("--js-runtimes");
            args.add("node");
        }
        YtDlpExtractor.appendCookieArgs(args);
        args.add("--user-agent");
        args.add("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36");
        args.add("-f");
        String safeId = assertSafeFormatId(chosen.getFormatId());
        String formatSpec = safeId;
        if (chosen.isHasVideo() && !chosen.isHasAudio()) {
            // Prefer AAC (m4a) audio for maximum MP4/Android compatibility, falling back to any bestaudio.
            formatSpec = safeId + "+bestaudio[ext=m4a]/" + safeId + "+bestaudio/best";
        }
        args.add(formatSpec);
        if (!"mp3".equals(container)) {
            args.add("--merge-output-format");
            args.add("mkv".equals(container) ? "mkv" : "mp4");
        }
        args.add("-o");
        args.add(outFile.getAbsolutePath());
        args.add(sourceUrl);
        return args;
    }

    /** Only allow a conservative charset in format ids to avoid any injection surface. */
    private String assertSafeFormatId(String id) {
        if (id == null || !id.matches("[A-Za-z0-9+._/-]{1,64}")) {
            throw new AppException(AppErrorCode.FORMAT_UNAVAILABLE, "Invalid format identifier.");
        }
        return id;
    }

    private File postProcess(DownloadJob job, File dir, File downloaded, MediaFormat chosen, String container) throws Exception {
        if ("mp3".equals(container)) {
            File mp3 = new File(dir, "output.mp3");
            if (!processor.extractAudioToMp3(downloaded, mp3)) return null;
            return mp3;
        }
        // Video: if yt-dlp already produced a merged mp4 matching our container, use it.
        if ("mp4".equals(container) && downloaded.exists() && downloaded.length() > 0) {
            return downloaded;
        }
        // Otherwise convert/remux to the requested container.
        File conv = new File(dir, "output." + container);
        if (!processor.convertToFile(downloaded, container, conv)) return null;
        return conv;
    }

    private void onProgressLine(DownloadJob job, String line) {
        Matcher m = YT_PROGRESS.matcher(line);
        if (m.find()) {
            try {
                double pct = Double.parseDouble(m.group(1));
                long total = parseSize(m.group(2), m.group(3));
                double speed = parseSize(m.group(4), m.group(5));
                job.setProgressPercent((int) Math.round(pct));
                if (total > 0) {
                    job.setTotalBytes(total);
                    job.setDownloadedBytes((long) (total * pct / 100.0));
                }
                job.setSpeedBytesPerSec(speed);
                if (m.group(6) != null) {
                    job.setEtaSeconds(parseHhMmSs(m.group(6)));
                } else if (speed > 0 && total > 0) {
                    long remaining = total - (long) (total * pct / 100.0);
                    job.setEtaSeconds(Math.max(0, (long) (remaining / speed)));
                }
                job.touch();
            } catch (NumberFormatException ignored) {}
        }
    }

    private void waitForOrCancelled(Process p, DownloadJob job) throws InterruptedException {
        long deadlineMs = props.processTimeoutSeconds() > 0
                ? System.currentTimeMillis() + props.processTimeoutSeconds() * 1000L
                : Long.MAX_VALUE;
        while (p.isAlive()) {
            if (job.getStatus() == JobStatus.CANCELLED) {
                SafeProcessRunner.destroyTree(p);
                return;
            }
            if (System.currentTimeMillis() > deadlineMs) {
                SafeProcessRunner.destroyTree(p);
                throw new AppException(AppErrorCode.DOWNLOAD_FAILED, "Download timed out. Please try again.");
            }
            Thread.sleep(250);
        }
    }

    private void failJob(DownloadJob job, AppErrorCode code, String msg) {
        if (job.transitionTo(JobStatus.FAILED)) {
            job.setErrorCode(code.code());
            job.setStage("failed");
            log.warn("[{}] FAILED code={}", job.getJobId(), code.code());
        }
    }

    // ---------- helpers ----------

    private String resolveSourceUrl(MediaInfo media) {
        // MediaInfo carries the source URL internally for the extractor; never serialized to clients.
        return media.getSourceUrl();
    }

    private String normalizeContainer(String c, MediaFormat chosen) {
        if (c == null) return "mp4";
        String lc = c.trim().toLowerCase();
        if (lc.equals("mp4") || lc.equals("webm") || lc.equals("mkv") || lc.equals("mp3")) return lc;
        return null;
    }

    private String finalExtension(String container) {
        return "mp3".equals(container) ? "mp3" : container;
    }

    /** Sanitize a title into a safe filename (Section 44). No path separators, no traversal. */
    public static String sanitizeFilename(String name) {
        if (name == null || name.isBlank()) return "media";
        String s = name.replaceAll("[\\\\/:*?\"<>|]", "_");
        s = s.replace("..", "_").trim();
        if (s.isEmpty()) return "media";
        if (s.length() > 120) s = s.substring(0, 120);
        return s;
    }

    private long parseSize(String num, String unit) {
        double v = Double.parseDouble(num);
        String u = unit == null ? "" : unit.toUpperCase();
        if (u.startsWith("T")) v *= 1024L * 1024 * 1024 * 1024;
        else if (u.startsWith("G")) v *= 1024L * 1024 * 1024;
        else if (u.startsWith("M")) v *= 1024L * 1024;
        else if (u.startsWith("K")) v *= 1024L;
        return (long) v;
    }

    private long parseHhMmSs(String hhmmss) {
        String[] parts = hhmmss.split(":");
        try {
            if (parts.length == 3) return Long.parseLong(parts[0]) * 3600 + Long.parseLong(parts[1]) * 60 + Long.parseLong(parts[2]);
            if (parts.length == 2) return Long.parseLong(parts[0]) * 60 + Long.parseLong(parts[1]);
        } catch (NumberFormatException ignored) {}
        return 0;
    }
}
