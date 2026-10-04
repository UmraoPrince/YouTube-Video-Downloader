package com.quickfetch.model;

/**
 * Access levels. MVP only uses FREE (no auth/payment). The enum is designed so
 * PREMIUM can be added later without touching download logic (Section 13).
 */
public enum AccessLevel {
    FREE,
    PREMIUM
}
