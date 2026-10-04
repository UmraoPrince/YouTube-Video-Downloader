package com.quickfetch.repository;

import com.quickfetch.model.DownloadJob;

import java.util.Collection;
import java.util.Optional;

/** Storage abstraction for download jobs. In-memory for MVP; swap for a DB later. */
public interface JobRepository {
    void save(DownloadJob job);
    Optional<DownloadJob> findById(String jobId);
    Collection<DownloadJob> all();
    long countActiveByClient(String clientKey);
    void remove(String jobId);
}
