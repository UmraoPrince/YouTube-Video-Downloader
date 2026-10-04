package com.quickfetch.repository;

import com.quickfetch.model.DownloadJob;
import com.quickfetch.model.JobStatus;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

@Repository
public class InMemoryJobRepository implements JobRepository {
    private final Map<String, DownloadJob> store = new ConcurrentHashMap<>();

    @Override public void save(DownloadJob job) { store.put(job.getJobId(), job); }

    @Override public Optional<DownloadJob> findById(String jobId) {
        return jobId == null ? Optional.empty() : Optional.ofNullable(store.get(jobId));
    }

    @Override public Collection<DownloadJob> all() { return store.values(); }

    @Override public long countActiveByClient(String clientKey) {
        if (clientKey == null) return 0;
        return store.values().stream()
                .filter(j -> clientKey.equals(j.getClientKey()))
                .filter(j -> isActive(j.getStatus()))
                .count();
    }

    @Override public void remove(String jobId) { if (jobId != null) store.remove(jobId); }

    private boolean isActive(JobStatus s) {
        return s == JobStatus.QUEUED || s == JobStatus.DOWNLOADING || s == JobStatus.PROCESSING;
    }
}
