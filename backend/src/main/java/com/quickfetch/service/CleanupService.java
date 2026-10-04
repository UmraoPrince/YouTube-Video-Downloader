package com.quickfetch.service;

import com.quickfetch.config.AppProperties;
import com.quickfetch.model.DownloadJob;
import com.quickfetch.model.JobStatus;
import com.quickfetch.repository.JobRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.io.File;
import java.nio.file.Files;
import java.util.Comparator;

/**
 * Temporary file management (Section 24) and process/job hygiene (Section 46):
 *  - periodic sweep expires completed jobs past retention and deletes their files,
 *  - on startup, cleans up stale active jobs left by a previous run (no orphaned state).
 */
@Service
public class CleanupService {

    private static final Logger log = LoggerFactory.getLogger(CleanupService.class);
    private final AppProperties props;
    private final JobRepository jobRepo;

    public CleanupService(AppProperties props, JobRepository jobRepo) {
        this.props = props;
        this.jobRepo = jobRepo;
    }

    /** On startup: mark any leftover active jobs as FAILED (their processes are gone) and wipe temp dirs. */
    @EventListener(ApplicationReadyEvent.class)
    public void recoverOnStartup() {
        long now = System.currentTimeMillis();
        for (DownloadJob j : jobRepo.all()) {
            JobStatus s = j.getStatus();
            if (s == JobStatus.QUEUED || s == JobStatus.DOWNLOADING || s == JobStatus.PROCESSING) {
                log.warn("startup: marking stale job {} ({}) as FAILED", j.getJobId(), s);
                j.transitionTo(JobStatus.FAILED);
                j.setErrorCode("SERVER_RESTARTED");
                deleteJobDir(j.getJobId());
            }
        }
        // Also remove any orphaned job directories not tracked in memory.
        File jobsRoot = new File(props.storageDir(), "jobs");
        if (jobsRoot.isDirectory()) {
            File[] kids = jobsRoot.listFiles(File::isDirectory);
            if (kids != null) {
                for (File d : kids) {
                    boolean tracked = jobRepo.findById(d.getName()).isPresent();
                    if (!tracked) {
                        log.info("startup: removing untracked job dir {}", d.getName());
                        deleteRecursively(d);
                    }
                }
            }
        }
        log.info("startup recovery complete at {}", now);
    }

    /** Periodic sweep: expire completed jobs whose retention window has elapsed. */
    @Scheduled(fixedDelay = 60_000L)
    public void sweepExpired() {
        long now = System.currentTimeMillis();
        long retentionMs = props.completedJobRetentionMinutes() * 60_000L;
        for (DownloadJob j : jobRepo.all()) {
            if (j.getStatus() == JobStatus.COMPLETED
                    && (now - j.getUpdatedAtEpochMs()) > retentionMs) {
                log.info("expiring job {} after retention", j.getJobId());
                j.transitionTo(JobStatus.EXPIRED);
                deleteJobDir(j.getJobId());
                jobRepo.remove(j.getJobId());
            }
        }
    }

    public void deleteJobDir(String jobId) {
        File dir = new File(new File(props.storageDir(), "jobs"), jobId);
        deleteRecursively(dir);
    }

    private void deleteRecursively(File f) {
        if (f == null || !f.exists()) return;
        if (f.isDirectory()) {
            File[] kids = f.listFiles();
            if (kids != null) {
                for (File k : kids) deleteRecursively(k);
            }
        }
        if (!f.delete()) {
            log.warn("could not delete {}", f.getAbsolutePath());
        }
    }
}
