package com.quickfetch.validation;

import com.quickfetch.exception.AppException;
import com.quickfetch.model.AppErrorCode;
import org.junit.jupiter.api.Test;

import java.net.URI;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class UrlValidatorTest {

    private final UrlValidator v = new UrlValidator();

    @Test void rejects_empty() {
        assertThatThrownBy(() -> v.validateAndResolve("")).isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getCode()).isEqualTo(AppErrorCode.INVALID_URL);
        assertThatThrownBy(() -> v.validateAndResolve(null)).isInstanceOf(AppException.class);
        assertThatThrownBy(() -> v.validateAndResolve("   ")).isInstanceOf(AppException.class);
    }

    @Test void rejects_bad_scheme() {
        assertThatThrownBy(() -> v.validateAndResolve("ftp://example.com/x"))
                .isInstanceOf(AppException.class);
        assertThatThrownBy(() -> v.validateAndResolve("not a url"))
                .isInstanceOf(AppException.class);
    }

    @Test void rejects_localhost_ssrf() {
        assertThatThrownBy(() -> v.validateAndResolve("http://localhost:8080/admin"))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getCode()).isEqualTo(AppErrorCode.INVALID_URL);
    }

    @Test void accepts_public_https_url() throws Exception {
        URI uri = v.validateAndResolve("https://www.youtube.com/watch?v=dQw4w9WgXcQ");
        assertThat(uri.getHost()).containsIgnoringCase("youtube.com");
    }
}
