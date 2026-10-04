package com.quickfetch.repository;

import com.quickfetch.model.MediaInfo;

/** Storage abstraction for analyzed media metadata. In-memory for MVP; swap for a DB later. */
public interface MediaRepository {
    void save(MediaInfo info);
    MediaInfo findById(String mediaId);
    void evict(String mediaId);
}
