package com.quickfetch.util;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;

/**
 * Runs external processes (yt-dlp / ffmpeg) SAFELY:
 *  - arguments are passed as an explicit List, never concatenated into a shell string
 *    (Section 17 - prevents command injection),
 *  - stdout/stderr consumed on separate threads so pipes never block,
 *  - hard timeout enforced,
 *  - caller can cancel by destroying the process tree.
 */
public final class SafeProcessRunner {

    private static final Logger log = LoggerFactory.getLogger(SafeProcessRunner.class);

    public record Result(int exitCode, String stdoutTail, String stderrTail) {}

    private SafeProcessRunner() {}

    /**
     * Run a process with a timeout and capture output tails.
     * @param args full argv (program + args), no shell interpolation
     * @param workDir working directory (the job dir)
     * @param timeout hard cap
     * @param onLine optional callback for streaming lines (e.g. progress parsing)
     */
    public static Result run(List<String> args, java.io.File workDir, Duration timeout,
                             BiConsumer<Boolean, String> onLine) throws IOException, InterruptedException {
        ProcessBuilder pb = new ProcessBuilder(args);
        pb.directory(workDir);
        // Do NOT inherit stdio; we consume it ourselves.
        pb.redirectErrorStream(false);
        Process p = pb.start();

        StringBuilder outTail = tailBuffer();
        StringBuilder errTail = tailBuffer();

        Thread outThread = drain(p.getInputStream(), true, outTail, onLine);
        Thread errThread = drain(p.getErrorStream(), false, errTail, onLine);

        boolean finished = p.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS);
        if (!finished) {
            destroyTree(p);
            p.destroyForcibly();
            throw new ProcessTimeoutException("Process exceeded " + timeout.toSeconds() + "s limit");
        }

        joinQuietly(outThread);
        joinQuietly(errThread);

        int code = p.exitValue();
        return new Result(code, outTail.toString(), errTail.toString());
    }

    /** Returns a Process that the caller manages (for long-running downloads with live progress). */
    public static Process start(List<String> args, java.io.File workDir,
                                BiConsumer<Boolean, String> onLine) throws IOException {
        ProcessBuilder pb = new ProcessBuilder(args);
        pb.directory(workDir);
        Process p = pb.start();
        Thread outThread = drain(p.getInputStream(), true, tailBuffer(), onLine);
        Thread errThread = drain(p.getErrorStream(), false, tailBuffer(), onLine);
        return p;
    }

    private static Thread drain(java.io.InputStream in, boolean isOut, StringBuilder sink,
                                BiConsumer<Boolean, String> onLine) {
        Thread t = new Thread(() -> {
            try (BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                String line;
                while ((line = r.readLine()) != null) {
                    append(sink, line);
                    if (onLine != null) {
                        try { onLine.accept(isOut, line); } catch (Exception ignored) {}
                    }
                }
            } catch (IOException e) {
                log.debug("drain ended: {}", e.getMessage());
            }
        });
        t.setDaemon(true);
        t.start();
        return t;
    }

    private static StringBuilder tailBuffer() {
        return new StringBuilder();
    }

    private static synchronized void append(StringBuilder sb, String line) {
        sb.append(line).append('\n');
        // keep only last ~4 MB to bound memory (yt-dlp JSON for a video with many formats can be 200 KB+)
        if (sb.length() > 4_000_000) {
            sb.delete(0, sb.length() - 4_000_000);
        }
    }

    private static void joinQuietly(Thread t) {
        try { t.join(2000); } catch (InterruptedException ignored) { Thread.currentThread().interrupt(); }
    }

    /** Destroy the process and its child processes (best effort across platforms). */
    public static void destroyTree(Process p) {
        if (p == null || !p.isAlive()) return;
        try {
            // Java 9+: destroyForcibly kills the direct process; also kill descendants via PID where possible.
            var pidHandle = p.descendants();
            for (var child : pidHandle.toList()) {
                child.onExit().thenAccept(ph -> ph.destroyForcibly());
            }
        } catch (Throwable ignored) {}
        p.destroyForcibly();
    }

    /** Exception indicating a process ran past its configured timeout. */
    public static class ProcessTimeoutException extends RuntimeException {
        public ProcessTimeoutException(String msg) { super(msg); }
    }
}
