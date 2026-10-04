// Cleanup + expiry (mirrors CleanupService.java): startup recovery and periodic sweep.
import fs from 'node:fs';
import path from 'node:path';
import { CONFIG } from '../config.js';
import { jobStore } from '../repository/store.js';
import { JobStatus } from '../model/downloadJob.js';

export function recoverOnStartup() {
  const jobsDir = path.join(CONFIG.storageDir, 'jobs');
  if (!fs.existsSync(jobsDir)) return;
  // In-memory store is empty at boot: any leftover job dirs are orphaned -> remove them.
  for (const entry of fs.readdirSync(jobsDir, { withFileTypes: true })) {
    if (!entry.isDirectory()) continue;
    const job = [...jobStore.values()].find(j => j.jobId === entry.name);
    if (!job) {
      fs.rmSync(path.join(jobsDir, entry.name), { recursive: true, force: true });
      console.log(`[cleanup] removed orphaned job dir ${entry.name}`);
    } else if ([JobStatus.QUEUED, JobStatus.DOWNLOADING, JobStatus.PROCESSING].includes(job.status)) {
      // A job that was active when the process died can never resume in MVP.
      job.transitionTo(JobStatus.FAILED);
      job.errorCode = 'DOWNLOAD_FAILED';
      job.stage = 'failed';
      console.log(`[cleanup] marked stale job ${job.jobId} as FAILED`);
    }
  }
}

export function startCleanupLoop(intervalMs = 60_000) {
  const timer = setInterval(() => {
    const now = Date.now();
    for (const job of jobStore.values()) {
      if (job.status !== JobStatus.COMPLETED) continue;
      if (now - job.updatedAt > CONFIG.completedJobRetentionMs) {
        if (job.outputFile && fs.existsSync(job.outputFile)) {
          try {
            const dir = path.dirname(path.dirname(job.outputFile)); // jobs/<jobId>/...
            fs.rmSync(dir, { recursive: true, force: true });
          } catch {}
        }
        job.transitionTo(JobStatus.EXPIRED);
        console.log(`[cleanup] expired job ${job.jobId}`);
      }
    }
  }, intervalMs);
  timer.unref?.();
  return timer;
}
