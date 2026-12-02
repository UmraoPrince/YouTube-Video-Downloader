package com.quickfetch.service;

import com.quickfetch.config.AppProperties;
import com.quickfetch.exception.AppException;
import com.quickfetch.extractor.MediaExtractor;
import com.quickfetch.model.*;
import com.quickfetch.policy.MediaAccessPolicy;
import com.quickfetch.policy.RateLimiter;
import com.quickfetch.repository.MediaRepository;
import com.quickfetch.validation.FormatNormalizer;
import com.quickfetch.validation.PlatformDetector;
import com.quickfetch.validation.UrlValidator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Orchestrates the analyze flow: validate -> detect platform -> extract metadata ->
 * normalize formats -> apply access policy -> cache (Sections 5, 10, 28, 29).
 */
@Service
public class MediaService {

    private static final Logger log = LoggerFactory.getLogger(MediaService.class);
    private static final long CACHE_TTL_MS = 15 * 60 * 1000L; // 15 min TTL for fast repeat lookups

    private final UrlValidator urlValidator;
    private final PlatformDetector platformDetector;
    private final MediaExtractor extractor;
    private final FormatNormalizer normalizer;
    private final MediaAccessPolicy accessPolicy;
    private final MediaRepository mediaRepo;
    private final RateLimiter rateLimiter;
    private final AppProperties props;

    /** Simple TTL cache keyed by SHA-256 of canonical URL. */
    private record CacheEntry(MediaInfo info, long expiresAtMs) {}
    private final ConcurrentHashMap<String, CacheEntry> cache = new ConcurrentHashMap<>();
    /** Single-flight map so concurrent analyzes of the same URL share one yt-dlp call. */
    private final ConcurrentHashMap<String, CompletableFuture<MediaInfo>> inFlight = new ConcurrentHashMap<>();

    public MediaService(UrlValidator urlValidator, PlatformDetector platformDetector,
                        MediaExtractor extractor, FormatNormalizer normalizer,
                        MediaAccessPolicy accessPolicy, MediaRepository mediaRepo,
                        RateLimiter rateLimiter, AppProperties props) {
        this.urlValidator = urlValidator;
        this.platformDetector = platformDetector;
        this.extractor = extractor;
        this.normalizer = normalizer;
        this.accessPolicy = accessPolicy;
        this.mediaRepo = mediaRepo;
        this.rateLimiter = rateLimiter;
        this.props = props;
    }

    public MediaInfo analyze(String rawUrl, String clientKey) {
        if (!rateLimiter.tryAcquire(clientKey)) {
            throw new AppException(AppErrorCode.RATE_LIMITED, "Too many requests. Please slow down.");
        }

        URI uri = urlValidator.validateAndResolve(rawUrl);
        Platform platform = platformDetector.detect(uri);
        if (platform == Platform.UNSUPPORTED) {
            throw new AppException(AppErrorCode.UNSUPPORTED_PLATFORM,
                    "This platform isn't supported yet. Try a YouTube, Instagram or Facebook link.");
        }

        // Cache check on canonical URL hash (Section 28/29).
        String key = sha256(normalizeUrl(uri, platform));
        CacheEntry hit = cache.get(key);
        long now = System.currentTimeMillis();
        if (hit != null && hit.expiresAtMs() > now) {
            log.info("cache hit for {}", key);
            return refreshMediaId(hit.info());
        }

        // Single-flight deduplication: share in-progress extraction for identical URLs.
        CompletableFuture<MediaInfo> newFuture = new CompletableFuture<>();
        CompletableFuture<MediaInfo> existing = inFlight.putIfAbsent(key, newFuture);
        if (existing != null) {
            try {
                return refreshMediaId(existing.join());
            } catch (CompletionException ce) {
                if (ce.getCause() instanceof AppException ae) throw ae;
                throw new AppException(AppErrorCode.CONTENT_UNAVAILABLE, "We couldn't analyze this media right now.", true, ce);
            }
        }

        try {
            MediaExtractor.ExtractionResult result = extractWithRetry(uri, platform);

            if (props.maxMediaDurationSeconds() > 0 && result.durationSeconds() != null
                    && result.durationSeconds() > props.maxMediaDurationSeconds()) {
                throw new AppException(AppErrorCode.CONTENT_UNAVAILABLE,
                        "This media exceeds the maximum allowed duration.");
            }

            List<MediaFormat> formats = normalizer.normalize(result.rawFormats());
            AccessLevel level = AccessLevel.FREE; // MVP
            for (MediaFormat f : formats) {
                boolean premium = f.getType() != null && "VIDEO".equalsIgnoreCase(f.getType())
                        && f.getHeight() != null
                        && accessPolicy.isPremiumLocked(f.getHeight(), level);
                f.setPremium(premium);
            }

            long doneAt = System.currentTimeMillis();
            MediaInfo info = new MediaInfo();
            info.setMediaId("M-" + UUID.randomUUID());
            info.setPlatform(platform.name());
            info.setTitle(result.title());
            info.setThumbnail(result.thumbnail());
            info.setDuration(result.durationSeconds());
            info.setFormats(formats);
            info.setCreatedAtEpochMs(doneAt);
            info.setSourceUrl(uri.toString()); // server-side only, used by the extractor later

            mediaRepo.save(info);
            if (cache.size() > 500) {
                cache.entrySet().removeIf(e -> e.getValue().expiresAtMs() <= doneAt);
            }
            cache.put(key, new CacheEntry(info, doneAt + CACHE_TTL_MS));
            log.info("analyzed {} platform={} formats={}", info.getMediaId(), platform, formats.size());
            newFuture.complete(info);
            return info;
        } catch (Throwable t) {
            newFuture.completeExceptionally(t);
            throw t;
        } finally {
            inFlight.remove(key, newFuture);
        }
    }

    private MediaExtractor.ExtractionResult extractWithRetry(URI uri, Platform platform) {
        int attempt = 0;
        while (true) {
            try {
                return extractor.extractMetadata(uri, platform);
            } catch (AppException e) {
                if (e.isTransientFailure() && attempt < props.maxRetries()) {
                    attempt++;
                    log.warn("transient extraction failure, retry {}/{}", attempt, props.maxRetries());
                    sleep(500L * attempt);
                    continue;
                }
                throw e;
            }
        }
    }

    /** Return a fresh copy of cached info so callers don't mutate shared state. */
    private MediaInfo refreshMediaId(MediaInfo src) {
        MediaInfo copy = new MediaInfo();
        copy.setMediaId(src.getMediaId());
        copy.setPlatform(src.getPlatform());
        copy.setTitle(src.getTitle());
        copy.setThumbnail(src.getThumbnail());
        copy.setDuration(src.getDuration());
        copy.setFormats(src.getFormats());
        copy.setSourceUrl(src.getSourceUrl());
        copy.setCreatedAtEpochMs(System.currentTimeMillis());
        mediaRepo.save(copy);
        return copy;
    }

    /** Canonicalize URL for cache hits (strips YouTube tracking params like si= / feature=). */
    private String normalizeUrl(URI uri, Platform platform) {
        if (platform == Platform.YOUTUBE) {
            String ytId = extractYoutubeId(uri);
            if (ytId != null) {
                return "yt:" + ytId;
            }
        }
        StringBuilder sb = new StringBuilder();
        sb.append(uri.getScheme()).append("://").append(uri.getHost().toLowerCase());
        if (uri.getPort() != -1) sb.append(':').append(uri.getPort());
        String path = uri.getPath();
        if (path != null && !path.isEmpty()) sb.append(path);
        if (uri.getRawQuery() != null) sb.append('?').append(uri.getRawQuery());
        return sb.toString();
    }

    private String extractYoutubeId(URI uri) {
        String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase();
        String path = uri.getPath() == null ? "" : uri.getPath();
        if (host.endsWith("youtu.be") && path.length() > 1) {
            return path.substring(1).split("/")[0];
        }
        if (path.startsWith("/shorts/") && path.length() > 8) {
            return path.substring(8).split("/")[0];
        }
        if (uri.getRawQuery() != null) {
            for (String pair : uri.getRawQuery().split("&")) {
                if (pair.startsWith("v=") && pair.length() > 2) {
                    return pair.substring(2);
                }
            }
        }
        return null;
    }

    private String sha256(String s) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] d = md.digest(s.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(d);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private void sleep(long ms) {
        try { Thread.sleep(ms); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }
}
