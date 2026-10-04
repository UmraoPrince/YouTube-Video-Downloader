package com.quickfetch.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Centralized, typed configuration for all QuickFetch business limits.
 * No magic numbers should appear in service/policy code - read them here.
 */
@ConfigurationProperties(prefix = "quickfetch")
public record AppProperties(
        String storageDir,
        int freeMaxHeight,
        int maxActiveJobsPerClient,
        int maxConcurrentWorkers,
        int queueCapacity,
        int maxRequestsPerMinutePerClient,
        long maxFileSizeBytes,
        int maxMediaDurationSeconds,
        int processTimeoutSeconds,
        int metadataTimeoutSeconds,
        int cleanupIntervalSeconds,
        int completedJobRetentionMinutes,
        int staleJobGraceSeconds,
        int maxRetries,
        String ytdlpBinary,
        String ffmpegBinary,
        String ffprobeBinary
) {
}
