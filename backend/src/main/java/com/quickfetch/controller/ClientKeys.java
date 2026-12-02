package com.quickfetch.controller;

/** Resolves an anonymous client key from the request (IP for MVP, Section 22). */
final class ClientKeys {
    private ClientKeys() {}

    static String resolve(String xForwardedFor, String remoteAddr) {
        if (xForwardedFor != null && !xForwardedFor.isBlank()) {
            // first hop is the originating client
            String first = xForwardedFor.split(",")[0].trim();
            if (!first.isEmpty()) return "ip:" + first;
        }
        if (remoteAddr != null && !remoteAddr.isBlank()) {
            return "ip:" + remoteAddr.trim();
        }
        return "ip:unknown";
    }
}
