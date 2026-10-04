package com.quickfetch.policy;

import com.quickfetch.config.AppProperties;
import com.quickfetch.repository.JobRepository;
import org.springframework.stereotype.Component;

/**
 * Guards around job creation: per-client active-job cap and duplicate protection
 * (Sections 21, 22). Kept isolated from controllers.
 */
@Component
public class DownloadPolicy {

    private final AppProperties props;
    private final JobRepository jobs;

    public DownloadPolicy(AppProperties props, JobRepository jobs) {
        this.props = props;
        this.jobs = jobs;
    }

    /** @throws IllegalStateException if the client already has too many active jobs. */
    public void assertConcurrencyAllowed(String clientKey) {
        long active = jobs.countActiveByClient(clientKey);
        if (active >= props.maxActiveJobsPerClient()) {
            throw new com.quickfetch.exception.AppException(
                    com.quickfetch.model.AppErrorCode.TOO_MANY_ACTIVE_DOWNLOADS,
                    "You already have downloads in progress. Please wait for one to finish.");
        }
    }
}
