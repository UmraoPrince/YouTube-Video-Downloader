package com.quickfetch.validation;

import com.quickfetch.model.Platform;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Centralized platform detection (Section 9). Hosts are matched against a table,
 * so adding a platform is a one-line change here rather than scattered if/else.
 */
@Component
public class PlatformDetector {

    /** host -> platform. Matched on exact host or as a suffix of the host (subdomains). */
    private final Map<String, Platform> hosts = new LinkedHashMap<>();

    public PlatformDetector() {
        // YouTube family
        register("youtube.com", Platform.YOUTUBE);
        register("youtu.be", Platform.YOUTUBE);
        register("music.youtube.com", Platform.YOUTUBE);
        // Instagram
        register("instagram.com", Platform.INSTAGRAM);
        // Facebook / FB watch
        register("facebook.com", Platform.FACEBOOK);
        register("fb.watch", Platform.FACEBOOK);
        register("fb.com", Platform.FACEBOOK);
    }

    private void register(String host, Platform p) {
        hosts.put(host.toLowerCase(Locale.ROOT), p);
    }

    public Platform detect(URI uri) {
        String host = uri.getHost();
        if (host == null) return Platform.UNSUPPORTED;
        host = host.toLowerCase(Locale.ROOT);
        // strip leading "www."
        if (host.startsWith("www.")) host = host.substring(4);

        // exact match first, then subdomain suffix match
        for (Map.Entry<String, Platform> e : hosts.entrySet()) {
            if (host.equals(e.getKey())) return e.getValue();
        }
        for (Map.Entry<String, Platform> e : hosts.entrySet()) {
            if (host.endsWith("." + e.getKey())) return e.getValue();
        }
        return Platform.UNSUPPORTED;
    }
}
