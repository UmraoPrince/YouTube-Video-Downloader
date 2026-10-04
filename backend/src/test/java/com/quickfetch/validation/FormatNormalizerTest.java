package com.quickfetch.validation;

import com.quickfetch.model.MediaFormat;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class FormatNormalizerTest {

    private final FormatNormalizer n = new FormatNormalizer();

    private MediaFormat video(String id, int h, String ext) {
        return MediaFormat.builder().formatId(id).type("VIDEO").height(h).width(h * 16 / 9)
                .extension(ext).hasVideo(true).hasAudio(true).quality(h + "p").build();
    }

    @Test void dedupes_by_height_and_sorts_desc() {
        List<MediaFormat> raw = List.of(
                video("a", 360, "webm"),
                video("b", 720, "mp4"),
                video("c", 360, "mp4"),   // duplicate height -> collapsed
                video("d", 1080, "mp4")
        );
        List<MediaFormat> out = n.normalize(raw);
        assertThat(out).extracting(MediaFormat::getHeight).containsExactly(1080, 720, 360);
    }

    @Test void prefers_mp4_when_same_height() {
        List<MediaFormat> raw = List.of(video("a", 720, "webm"), video("b", 720, "mp4"));
        List<MediaFormat> out = n.normalize(raw);
        assertThat(out).hasSize(1);
        assertThat(out.get(0).getExtension()).isEqualTo("mp4");
    }

    @Test void never_fabricates_missing_quality() {
        List<MediaFormat> raw = List.of(video("a", 480, "mp4"));
        List<MediaFormat> out = n.normalize(raw);
        assertThat(out).extracting(MediaFormat::getHeight).doesNotContain(720, 1080);
    }

    @Test void keeps_audio_options_labelled_audio() {
        MediaFormat audio = MediaFormat.builder().formatId("140").type("AUDIO")
                .extension("m4a").hasAudio(true).hasVideo(false).build();
        List<MediaFormat> out = n.normalize(List.of(video("a", 480, "mp4"), audio));
        assertThat(out).anySatisfy(f -> assertThat(f.getQuality()).isEqualTo("audio"));
    }
}
