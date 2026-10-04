package com.quickfetch.validation;

import com.quickfetch.exception.AppException;
import com.quickfetch.model.AppErrorCode;
import org.springframework.stereotype.Component;

import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.Locale;
import java.util.Set;

/**
 * Authoritative server-side URL validation (Section 8). Client-side checks are
 * convenience only and never trusted. Includes SSRF protection against
 * internal / private / link-local destinations.
 */
@Component
public class UrlValidator {

    private static final Set<String> ALLOWED_PROTOCOLS = Set.of("http", "https");
    private static final int MAX_URL_LENGTH = 2048;

    /** Validates syntax, protocol, length and resolves the host to block internal targets. */
    public URI validateAndResolve(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new AppException(AppErrorCode.INVALID_URL, "Please enter a URL.");
        }
        String url = raw.trim();
        if (url.length() > MAX_URL_LENGTH) {
            throw new AppException(AppErrorCode.INVALID_URL, "URL is too long.");
        }

        URI uri;
        try {
            uri = new URI(url);
        } catch (Exception e) {
            throw new AppException(AppErrorCode.INVALID_URL, "Please enter a valid URL.");
        }

        String scheme = uri.getScheme();
        if (scheme == null || !ALLOWED_PROTOCOLS.contains(scheme.toLowerCase(Locale.ROOT))) {
            throw new AppException(AppErrorCode.INVALID_URL, "Only HTTP(S) URLs are supported.");
        }
        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw new AppException(AppErrorCode.INVALID_URL, "Please enter a valid URL.");
        }

        // Block obvious literal internal hosts before DNS resolution.
        String lowerHost = host.toLowerCase(Locale.ROOT);
        if (lowerHost.equals("localhost") || lowerHost.equals("[::1]") || lowerHost.equals("::1")) {
            throw new AppException(AppErrorCode.INVALID_URL, "This address is not allowed.");
        }

        // Resolve and ensure the destination is not an internal/private/link-local range (SSRF guard).
        InetAddress addr;
        try {
            addr = InetAddress.getByName(host);
        } catch (UnknownHostException e) {
            throw new AppException(AppErrorCode.CONTENT_UNAVAILABLE,
                    "We couldn't resolve that address.", true /* transient */);
        }
        if (isBlockedAddress(addr)) {
            throw new AppException(AppErrorCode.INVALID_URL, "This address is not allowed.");
        }
        return uri;
    }

    /** True for loopback, site-local (RFC1918), link-local, anyLocal and other non-routable ranges. */
    private boolean isBlockedAddress(InetAddress a) {
        return a.isLoopbackAddress()          // 127.0.0.0/8, ::1
            || a.isSiteLocalAddress()         // 10/8, 172.16/12, 192.168/16
            || a.isLinkLocalAddress()         // 169.254/16, fe80::/10
            || a.isAnyLocalAddress()          // 0.0.0.0
            || a.isMulticastAddress();
    }
}
