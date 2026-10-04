package com.quickfetch.model;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DownloadJobStateMachineTest {

    private DownloadJob fresh() {
        return new DownloadJob("JOB-1", "M-1", "137+140", "ip:1.2.3.4");
    }

    @Test void valid_happy_path_transitions() {
        DownloadJob j = fresh();
        assertThat(j.getStatus()).isEqualTo(JobStatus.QUEUED);
        assertThat(j.transitionTo(JobStatus.DOWNLOADING)).isTrue();
        assertThat(j.transitionTo(JobStatus.PROCESSING)).isTrue();
        assertThat(j.transitionTo(JobStatus.COMPLETED)).isTrue();
        assertThat(j.transitionTo(JobStatus.EXPIRED)).isTrue();
    }

    @Test void rejects_idle_to_downloading() {
        // A job starts QUEUED, not IDLE->DOWNLOADING directly from a terminal state.
        DownloadJob j = fresh();
        j.transitionTo(JobStatus.FAILED);
        assertThat(j.transitionTo(JobStatus.DOWNLOADING)).isFalse(); // FAILED is terminal
        assertThat(j.getStatus()).isEqualTo(JobStatus.FAILED);
    }

    @Test void rejects_completed_back_to_downloading() {
        DownloadJob j = fresh();
        j.transitionTo(JobStatus.DOWNLOADING);
        j.transitionTo(JobStatus.COMPLETED);
        assertThat(j.transitionTo(JobStatus.DOWNLOADING)).isFalse();
        assertThat(j.getStatus()).isEqualTo(JobStatus.COMPLETED);
    }

    @Test void allows_cancellation_from_active_states() {
        DownloadJob j = fresh();
        assertThat(j.transitionTo(JobStatus.CANCELLED)).isTrue();
    }

    @Test void queued_can_fail_or_cancel() {
        DownloadJob a = fresh();
        assertThat(a.transitionTo(JobStatus.FAILED)).isTrue();
        DownloadJob b = fresh();
        assertThat(b.transitionTo(JobStatus.CANCELLED)).isTrue();
    }
}
