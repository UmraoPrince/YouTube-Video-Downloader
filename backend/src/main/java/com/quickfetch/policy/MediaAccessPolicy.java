package com.quickfetch.policy;

import com.quickfetch.config.AppProperties;
import com.quickfetch.model.AccessLevel;
import org.springframework.stereotype.Component;

/**
 * Free/Premium business policy (Section 13). Driven by configuration, not
 * hard-coded logic. MVP enforces FREE only; PREMIUM can be granted later
 * without touching download code.
 */
@Component
public class MediaAccessPolicy {

    private final AppProperties props;

    public MediaAccessPolicy(AppProperties props) {
        this.props = props;
    }

    /** Highest height a given level may download. Audio-only formats are always allowed. */
    public int maxAllowedHeight(AccessLevel level) {
        return switch (level) {
            case FREE -> props.freeMaxHeight();
            case PREMIUM -> Integer.MAX_VALUE;
        };
    }

    /** Whether a format of the given height is allowed for the access level. */
    public boolean isAllowed(int height, AccessLevel accessLevel) {
        return height <= maxAllowedHeight(accessLevel);
    }

    /** Whether a format should be shown as premium-locked to the given level. */
    public boolean isPremiumLocked(int height, AccessLevel accessLevel) {
        return !isAllowed(height, accessLevel);
    }
}
