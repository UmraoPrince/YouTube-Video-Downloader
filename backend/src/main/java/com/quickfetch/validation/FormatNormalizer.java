package com.quickfetch.validation;

import com.quickfetch.model.MediaFormat;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Normalizes raw extractor formats into a clean, de-duplicated list keyed by
 * actual available height (Section 12). Never invents a resolution that isn't
 * present. Prefers MP4-compatible stream combos for video (Section 56).
 */
@Component
public class FormatNormalizer {

    /**
     * @param rawFormats normalized-ish formats straight from the extractor
     * @return one representative per distinct height (video) + audio options, sorted desc by height
     */
    public List<MediaFormat> normalize(List<MediaFormat> rawFormats) {
        if (rawFormats == null || rawFormats.isEmpty()) return new ArrayList<>();

        // Group video formats by height; keep the best (largest estimated size / mp4-preferred) per height.
        Map<Integer, MediaFormat> byHeight = new LinkedHashMap<>();
        List<MediaFormat> audioOptions = new ArrayList<>();

        for (MediaFormat f : rawFormats) {
            if (f.getType() == null) continue;
            if ("AUDIO".equalsIgnoreCase(f.getType())) {
                audioOptions.add(f);
                continue;
            }
            Integer h = f.getHeight();
            if (h == null || h <= 0) continue;
            MediaFormat existing = byHeight.get(h);
            if (existing == null || isBetterVideoCandidate(f, existing)) {
                byHeight.put(h, f);
            }
        }

        List<MediaFormat> result = new ArrayList<>(byHeight.values());
        result.sort(Comparator.comparingInt(MediaFormat::getHeight).reversed());

        // Attach deduplicated audio-only options (best per extension, preferring non-DRC), labelled "audio".
        Map<String, MediaFormat> bestAudioByExt = new LinkedHashMap<>();
        for (MediaFormat a : audioOptions) {
            a.setQuality("audio");
            a.setType("AUDIO");
            String ext = a.getExtension() == null ? "audio" : a.getExtension().toLowerCase();
            if ("mp4".equals(ext) && a.getEstimatedSize() == null) {
                // Skip m3u8 audio-only stubs without size when direct streams exist unless nothing else exists.
                bestAudioByExt.putIfAbsent(ext, a);
                continue;
            }
            MediaFormat prev = bestAudioByExt.get(ext);
            if (prev == null || isBetterAudioCandidate(a, prev)) {
                bestAudioByExt.put(ext, a);
            }
        }
        result.addAll(bestAudioByExt.values());
        return result;
    }

    private boolean isBetterAudioCandidate(MediaFormat candidate, MediaFormat current) {
        boolean candDrc = candidate.getFormatId() != null && candidate.getFormatId().contains("-drc");
        boolean curDrc = current.getFormatId() != null && current.getFormatId().contains("-drc");
        if (candDrc != curDrc) return !candDrc;
        long cs = candidate.getEstimatedSize() == null ? -1 : candidate.getEstimatedSize();
        long rs = current.getEstimatedSize() == null ? -1 : current.getEstimatedSize();
        return cs > rs;
    }

    /** Prefer mp4 container, then larger known size, then presence of both streams. */
    private boolean isBetterVideoCandidate(MediaFormat candidate, MediaFormat current) {
        boolean candMp4 = "mp4".equalsIgnoreCase(candidate.getExtension());
        boolean curMp4 = "mp4".equalsIgnoreCase(current.getExtension());
        if (candMp4 != curMp4) return candMp4;
        long cs = candidate.getEstimatedSize() == null ? -1 : candidate.getEstimatedSize();
        long rs = current.getEstimatedSize() == null ? -1 : current.getEstimatedSize();
        if (cs != rs) return cs > rs;
        boolean candBoth = candidate.isHasVideo() && candidate.isHasAudio();
        boolean curBoth = current.isHasVideo() && current.isHasAudio();
        return candBoth && !curBoth;
    }

    /** Human label from an actual height. Returns null if not a real height (caller must not fabricate). */
    public String qualityLabel(Integer height) {
        if (height == null || height <= 0) return null;
        return height + "p";
    }

    /** Static convenience for callers that don't hold a bean reference. */
    public static String label(Integer height) {
        if (height == null || height <= 0) return null;
        return height + "p";
    }
}
