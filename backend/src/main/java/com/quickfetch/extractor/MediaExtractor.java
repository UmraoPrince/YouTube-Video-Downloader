package com.quickfetch.extractor;

import com.quickfetch.model.MediaFormat;
import com.quickfetch.model.Platform;

import java.net.URI;
import java.util.List;

/** Abstraction over the extraction engine so it can be swapped later (Section 58). */
public interface MediaExtractor {

    /** Extract metadata + available formats WITHOUT downloading the full media. */
    ExtractionResult extractMetadata(URI url, Platform platform);

    /** Result of a metadata extraction. */
    record ExtractionResult(String title, String thumbnail, Long durationSeconds,
                            List<MediaFormat> rawFormats) {}
}
