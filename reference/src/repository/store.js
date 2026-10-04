// In-memory repositories (mirror MediaRepository / JobRepository). Swap for a DB later.
import { JobStatus } from '../model/downloadJob.js';

const ACTIVE = new Set([JobStatus.QUEUED, JobStatus.DOWNLOADING, JobStatus.PROCESSING]);

export const mediaStore = new Map(); // mediaId -> MediaInfo
export const jobStore = new Map();   // jobId  -> DownloadJob

export function countActiveByClient(clientKey) {
  let n = 0;
  for (const j of jobStore.values()) {
    if (j.clientKey === clientKey && ACTIVE.has(j.status)) n++;
  }
  return n;
}
