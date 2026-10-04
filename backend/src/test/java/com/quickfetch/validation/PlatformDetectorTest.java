package com.quickfetch.validation;

import com.quickfetch.model.Platform;
import org.junit.jupiter.api.Test;

import java.net.URI;

import static org.assertj.core.api.Assertions.assertThat;

class PlatformDetectorTest {

    private final PlatformDetector d = new PlatformDetector();

    @Test void detects_youtube_variants() {
        assertThat(d.detect(URI.create("https://www.youtube.com/watch?v=x"))).isEqualTo(Platform.YOUTUBE);
        assertThat(d.detect(URI.create("https://youtu.be/x"))).isEqualTo(Platform.YOUTUBE);
        assertThat(d.detect(URI.create("https://music.youtube.com/podcast/y"))).isEqualTo(Platform.YOUTUBE);
    }

    @Test void detects_instagram_and_facebook() {
        assertThat(d.detect(URI.create("https://www.instagram.com/reel/z"))).isEqualTo(Platform.INSTAGRAM);
        assertThat(d.detect(URI.create("https://www.facebook.com/watch?v=w"))).isEqualTo(Platform.FACEBOOK);
        assertThat(d.detect(URI.create("https://fb.watch/w"))).isEqualTo(Platform.FACEBOOK);
    }

    @Test void unknown_is_unsupported() {
        assertThat(d.detect(URI.create("https://example.com/video"))).isEqualTo(Platform.UNSUPPORTED);
    }
}
