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
import java.util.concurrent.ConcurrentHashMap;

/**
 * Orchestrates the analyze flow: validate -> detect platform -> extract metadata ->
 * normalize formats -> apply access policy -> cache (Sections 5, 10, 28, 29).
 */
@Service
public class MediaService {

    private static final Logger log = LoggerFactory.getLogger(MediaService.class);
    private static final long CACHE_TTL_MS = 5 * 60 * 1000L; // 5 min TTL (Section 28)

    private final UrlValidator urlValidator;
    private final PlatformDetector platformDetector;
    private final MediaExtractor extractor;
    private final FormatNormalizer normalizer;
    private final MediaAccessPolicy accessPolicy;
    private final MediaRepository mediaRepo;
    private final RateLimiter rateLimiter;
    private final AppProperties props;

    /** Simple TTL cache keyed by SHA-256 of normalized URL. */
    private record CacheEntry(MediaInfo info, long expiresAtMs) {}
    private final ConcurrentHashMap<String, CacheEntry> cache = new ConcurrentHashMap<>();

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

        // Cache check on normalized URL hash (Section 28/29).
        String key = sha256(normalizeUrl(uri));
        CacheEntry hit = cache.get(key);
        long now = System.currentTimeMillis();
        if (hit != null && hit.expiresAtMs() > now) {
            log.info("cache hit for {}", key);
            return refreshMediaId(hit.info());
        }

        // Extract with limited retries on transient failures only (Section 32).
        MediaExtractor.ExtractionResult result = extractWithRetry(uri, platform);

        List<MediaFormat> formats = normalizer.normalize(result.rawFormats());
        AccessLevel level = AccessLevel.FREE; // MVP
        for (MediaFormat f : formats) {
            boolean premium = f.getType() != null && "VIDEO".equalsIgnoreCase(f.getType())
                    && f.getHeight() != null
                    && accessPolicy.isPremiumLocked(f.getHeight(), level);
            f.setPremium(premium);
        }

        MediaInfo info = new MediaInfo();
        info.setMediaId("M-" + UUID.randomUUID());
        info.setPlatform(platform.name());
        info.setTitle(result.title());
        info.setThumbnail(result.thumbnail());
        info.setDuration(result.durationSeconds());
        info.setFormats(formats);
        info.setCreatedAtEpochMs(now);
        info.setSourceUrl(uri.toString()); // server-side only, used by the extractor later

        mediaRepo.save(info);
        cache.put(key, new CacheEntry(info, now + CACHE_TTL_MS));
        log.info("analyzed {} platform={} formats={}", info.getMediaId(), platform, formats.size());
        return info;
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

    /** Normalize URL for stable hashing: lowercase host, drop fragment, trim default ports. */
    private String normalizeUrl(URI uri) {
        StringBuilder sb = new StringBuilder();
        sb.append(uri.getScheme()).append("://").append(uri.getHost().toLowerCase());
        if (uri.getPort() != -1) sb.append(':').append(uri.getPort());
        String path = uri.getPath();
        if (path != null && !path.isEmpty()) sb.append(path);
        if (uri.getRawQuery() != null) sb.append('?').append(uri.getRawQuery());
        return sb.toString();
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
