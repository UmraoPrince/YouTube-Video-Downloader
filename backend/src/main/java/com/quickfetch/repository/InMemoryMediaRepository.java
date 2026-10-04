package com.quickfetch.repository;

import com.quickfetch.model.MediaInfo;
import org.springframework.stereotype.Repository;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Repository
public class InMemoryMediaRepository implements MediaRepository {
    private final Map<String, MediaInfo> store = new ConcurrentHashMap<>();

    @Override public void save(MediaInfo info) { store.put(info.getMediaId(), info); }
    @Override public MediaInfo findById(String mediaId) { return mediaId == null ? null : store.get(mediaId); }
    @Override public void evict(String mediaId) { if (mediaId != null) store.remove(mediaId); }
}
