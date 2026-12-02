package com.quickfetch.model.dto;

import com.quickfetch.model.AppErrorCode;
import com.quickfetch.model.DownloadJob;
import com.quickfetch.model.JobStatus;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DownloadStatusResponseTest {

    @Test
    void exposes_both_canonical_and_client_progress_fields() {
        DownloadJob job = new DownloadJob("JOB-1", "M-1", "137", "ip:1.2.3.4");
        job.transitionTo(JobStatus.DOWNLOADING);
        job.setProgressPercent(45);
        job.setDownloadedBytes(4500);
        job.setTotalBytes(10000);
        job.setSpeedBytesPerSec(2_500_000);

        DownloadStatusResponse resp = DownloadStatusResponse.from(job);

        assertThat(resp.getProgress()).isEqualTo(45);
        assertThat(resp.getProgressPercent()).isEqualTo(45);
        assertThat(resp.getDownloaded()).isEqualTo(4500L);
        assertThat(resp.getDownloadedBytes()).isEqualTo(4500L);
        assertThat(resp.getTotal()).isEqualTo(10000L);
        assertThat(resp.getTotalBytes()).isEqualTo(10000L);
        assertThat(resp.getSpeedBytesPerSec()).isEqualTo(2_500_000d);
        assertThat(resp.getSpeed()).isNotBlank();
    }

    @Test
    void exposes_filename_when_completed_and_message_when_failed() {
        DownloadJob ok = new DownloadJob("JOB-2", "M-1", "137", "ip:1.2.3.4");
        ok.transitionTo(JobStatus.DOWNLOADING);
        ok.transitionTo(JobStatus.PROCESSING);
        ok.setOutputFile("/tmp/output.mp4");
        ok.setOutputFilename("Sample_1080p.mp4");
        ok.transitionTo(JobStatus.COMPLETED);

        DownloadStatusResponse okResp = DownloadStatusResponse.from(ok);
        assertThat(okResp.getFileReady()).isTrue();
        assertThat(okResp.getDownloadable()).isTrue();
        assertThat(okResp.getOutputFilename()).isEqualTo("Sample_1080p.mp4");

        DownloadJob fail = new DownloadJob("JOB-3", "M-1", "137", "ip:1.2.3.4");
        fail.transitionTo(JobStatus.FAILED);
        fail.setErrorCode(AppErrorCode.DOWNLOAD_FAILED.code());

        DownloadStatusResponse failResp = DownloadStatusResponse.from(fail);
        assertThat(failResp.getErrorCode()).isEqualTo("DOWNLOAD_FAILED");
        assertThat(failResp.getErrorMessage()).isNotBlank();
    }
}
