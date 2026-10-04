// Download job + controlled state machine (mirrors DownloadJob.java).
export const JobStatus = {
  QUEUED: 'QUEUED', DOWNLOADING: 'DOWNLOADING', PROCESSING: 'PROCESSING',
  COMPLETED: 'COMPLETED', FAILED: 'FAILED', CANCELLED: 'CANCELLED', EXPIRED: 'EXPIRED',
};

const TRANSITIONS = {
  [JobStatus.QUEUED]: new Set([JobStatus.DOWNLOADING, JobStatus.CANCELLED, JobStatus.FAILED]),
  [JobStatus.DOWNLOADING]: new Set([JobStatus.PROCESSING, JobStatus.COMPLETED, JobStatus.CANCELLED, JobStatus.FAILED]),
  [JobStatus.PROCESSING]: new Set([JobStatus.COMPLETED, JobStatus.CANCELLED, JobStatus.FAILED]),
  [JobStatus.COMPLETED]: new Set([JobStatus.EXPIRED]),
  [JobStatus.FAILED]: new Set(),
  [JobStatus.CANCELLED]: new Set(),
  [JobStatus.EXPIRED]: new Set(),
};

export function isValidTransition(from, to) {
  return (TRANSITIONS[from] || new Set()).has(to);
}

export class DownloadJob {
  constructor(jobId, mediaId, formatId, clientKey) {
    this.jobId = jobId;
    this.mediaId = mediaId;
    this.formatId = formatId;
    this.clientKey = clientKey;
    this.createdAt = Date.now();
    this.updatedAt = Date.now();
    this.status = JobStatus.QUEUED;
    this.progressPercent = -1; // -1 => indeterminate
    this.downloadedBytes = 0;
    this.totalBytes = 0;
    this.speedBytesPerSec = 0;
    this.etaSeconds = null;
    this.stage = 'queued';
    this.outputFile = null;
    this.outputFilename = null;
    this.errorCode = null;
    this.process = null; // live child process handle
  }
  transitionTo(next) {
    if (!isValidTransition(this.status, next)) return false;
    this.status = next;
    this.updatedAt = Date.now();
    return true;
  }
  touch() { this.updatedAt = Date.now(); }
}
