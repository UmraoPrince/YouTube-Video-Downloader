package com.quickfetch.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class FilenameSanitizerTest {

    @Test void strips_path_separators_and_traversal() {
        assertThat(DownloadService.sanitizeFilename("../../etc/passwd")).doesNotContain("..");
        assertThat(DownloadService.sanitizeFilename("a/b\\c:d*e?f\"g<h>i|j")).matches("[^\\\\/:*?\"<>|]+");
    }

    @Test void handles_null_and_blank() {
        assertThat(DownloadService.sanitizeFilename(null)).isEqualTo("media");
        assertThat(DownloadService.sanitizeFilename("   ")).isEqualTo("media");
    }

    @Test void truncates_long_names() {
        String longName = "x".repeat(500);
        assertThat(DownloadService.sanitizeFilename(longName).length()).isLessThanOrEqualTo(120);
    }

    @Test void keeps_normal_titles_intact() {
        assertThat(DownloadService.sanitizeFilename("My Cool Video (HD)")).isEqualTo("My Cool Video (HD)");
    }
}
