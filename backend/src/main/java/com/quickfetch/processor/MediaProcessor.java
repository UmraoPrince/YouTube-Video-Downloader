package com.quickfetch.processor;

import java.io.File;

/** Abstraction over media processing (Section 58). */
public interface MediaProcessor {

    /**
     * Merge separate video + audio streams into a single output, preferring stream copy.
     * @return true on success
     */
    boolean mergeStreams(File videoFile, File audioFile, File outputFile);

    /** Extract audio from a source to MP3 (Section 57). */
    boolean extractAudioToMp3(File sourceFile, File outputFile);

    /** Convert/remux a single file to the requested container when necessary. */
    boolean convertToFile(File inputFile, String targetContainer, File outputFile);
}
