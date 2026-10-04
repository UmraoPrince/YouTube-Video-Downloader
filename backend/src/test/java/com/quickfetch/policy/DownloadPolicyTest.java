package com.quickfetch.policy;

import com.quickfetch.config.AppProperties;
import com.quickfetch.exception.AppException;
import com.quickfetch.model.AppErrorCode;
import com.quickfetch.model.DownloadJob;
import com.quickfetch.model.JobStatus;
import com.quickfetch.repository.InMemoryJobRepository;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DownloadPolicyTest {

    private final AppProperties props = new AppProperties(
            "/tmp/qf", 480, 2, 2, 50, 10, 2L * 1024 * 1024 * 1024, 3600,
            900, 60, 60, 15, 120, 2, "yt-dlp", "ffmpeg", "ffprobe");
    private final InMemoryJobRepository repo = new InMemoryJobRepository();
    private final DownloadPolicy policy = new DownloadPolicy(props, repo);

    @Test void allows_up_to_limit_then_blocks_duplicate() {
        String client = "ip:9.9.9.9";
        // Two active jobs is the limit.
        repo.save(new DownloadJob("JOB-1", "M-1", "f1", client)); // QUEUED (active)
        assertThatCode(() -> policy.assertConcurrencyAllowed(client)).doesNotThrowAnyException();

        repo.save(new DownloadJob("JOB-2", "M-1", "f1", client)); // second active
        // Now at the limit -> next one must be rejected (duplicate protection).
        assertThatThrownBy(() -> policy.assertConcurrencyAllowed(client))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getCode())
                .isEqualTo(AppErrorCode.TOO_MANY_ACTIVE_DOWNLOADS);
    }

    @Test void completed_jobs_do_not_count_as_active() {
        String client = "ip:8.8.8.8";
        DownloadJob j = new DownloadJob("JOB-1", "M-1", "f1", client);
        j.transitionTo(JobStatus.DOWNLOADING);
        j.transitionTo(JobStatus.COMPLETED);
        repo.save(j);
        // Completed doesn't block a new job.
        assertThatCode(() -> policy.assertConcurrencyAllowed(client)).doesNotThrowAnyException();
    }
}
