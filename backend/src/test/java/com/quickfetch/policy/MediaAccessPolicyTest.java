package com.quickfetch.policy;

import com.quickfetch.config.AppProperties;
import com.quickfetch.model.AccessLevel;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class MediaAccessPolicyTest {

    private final AppProperties props = new AppProperties(
            "/tmp/qf", 480, 2, 2, 50, 10, 2L * 1024 * 1024 * 1024, 3600,
            900, 60, 60, 15, 120, 2, "yt-dlp", "ffmpeg", "ffprobe");
    private final MediaAccessPolicy policy = new MediaAccessPolicy(props);

    @Test void free_allows_up_to_480() {
        assertThat(policy.isAllowed(240, AccessLevel.FREE)).isTrue();
        assertThat(policy.isAllowed(360, AccessLevel.FREE)).isTrue();
        assertThat(policy.isAllowed(480, AccessLevel.FREE)).isTrue();
    }

    @Test void free_blocks_above_480() {
        assertThat(policy.isAllowed(720, AccessLevel.FREE)).isFalse();
        assertThat(policy.isAllowed(1080, AccessLevel.FREE)).isFalse();
        assertThat(policy.isAllowed(2160, AccessLevel.FREE)).isFalse();
    }

    @Test void premium_locks_reflect_policy() {
        assertThat(policy.isPremiumLocked(480, AccessLevel.FREE)).isFalse();
        assertThat(policy.isPremiumLocked(720, AccessLevel.FREE)).isTrue();
    }

    @Test void premium_allows_higher() {
        assertThat(policy.isAllowed(1080, AccessLevel.PREMIUM)).isTrue();
        assertThat(policy.isAllowed(2160, AccessLevel.PREMIUM)).isTrue();
    }
}
