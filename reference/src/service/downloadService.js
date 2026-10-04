// Download job lifecycle (mirrors DownloadService.java): server-side re-validation,
// access policy, worker pool, safe yt-dlp + ffmpeg, real progress, validation, cleanup.
import crypto from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';
import { AppError, ErrorCode } from '../errors.js';
import { CONFIG } from '../config.js';
import { AccessLevel, isAllowed } from '../policy/accessPolicy.js';
import { mediaStore, jobStore, countActiveByClient } from '../repository/store.js';
import { DownloadJob, JobStatus } from '../model/downloadJob.js';
import { startStreaming, killTree } from '../util/safeProcess.js';
import { extractAudioToMp3, convertToFile } from '../processor/ffmpegProcessor.js';
import { validate } from '../processor/outputValidator.js';

// Bounded worker pool (Section 23).
let activeWorkers = 0;
const queue = [];

async function pump() {
  if (activeWorkers >= CONFIG.maxConcurrentWorkers) return;
  const item = queue.shift();
  if (!item) return;
  activeWorkers++;
  try { await runJob(item.job, item.media, item.chosen, item.container); }
  finally { activeWorkers--; pump(); }
}

export function createDownload(rawMediaId, rawFormatId, requestedQuality, container, clientKey) {
  const media = mediaStore.get(rawMediaId);
  if (!media) throw new AppError(ErrorCode.FORMAT_UNAVAILABLE, 'This media is no longer available. Please analyze again.');

  const chosen = media.formats.find(f => f.formatId === rawFormatId);
  if (!chosen) throw new AppError(ErrorCode.FORMAT_UNAVAILABLE, "That format isn't available for this media.");

  if (requestedQuality != null && chosen.height != null && requestedQuality !== chosen.height)
    throw new AppError(ErrorCode.FORMAT_UNAVAILABLE, "Requested quality doesn't match an available format.");

  const cont = normalizeContainer(container, chosen);
  if (!cont) throw new AppError(ErrorCode.FORMAT_UNAVAILABLE, 'Unsupported container.');

  // Authoritative premium gate (Section 13/14).
  if (chosen.type === 'VIDEO' && chosen.height != null && !isAllowed(chosen.height, AccessLevel.FREE))
    throw new AppError(ErrorCode.PREMIUM_REQUIRED, `${chosen.height}p and higher require Premium.`);

  // Concurrency / duplicate guard (Section 21/22).
  if (countActiveByClient(clientKey) >= CONFIG.maxActiveJobsPerClient)
    throw new AppError(ErrorCode.TOO_MANY_ACTIVE_DOWNLOADS, 'You already have downloads in progress. Please wait for one to finish.');

  const jobId = 'JOB-' + crypto.randomUUID();
  const job = new DownloadJob(jobId, media.mediaId, chosen.formatId, clientKey);
  jobStore.set(jobId, job);
  console.log(`[${jobId}] CREATED media=${media.mediaId} format=${chosen.formatId} container=${cont}`);

  queue.push({ job, media, chosen, container: cont });
  pump();
  return job;
}

async function runJob(job, media, chosen, container) {
  const dir = path.join(CONFIG.storageDir, 'jobs', job.jobId);
  fs.mkdirSync(dir, { recursive: true });
  let process = null;
  try {
    if (!job.transitionTo(JobStatus.DOWNLOADING)) return;
    job.stage = 'downloading';
    job.progressPercent = -1;

    const targetExt = container === 'mp3' ? 'm4a' : 'mp4';
    const outBase = path.join(dir, 'output.' + targetExt);

    const args = buildYtDlpArgs(media, chosen, outBase);
    console.log(`[${job.jobId}] DOWNLOAD_STARTED`);
    process = startStreaming(args, dir, (isOut, line) => onProgressLine(job, line));
    job.process = process;

    await waitForOrCancelled(process, job);
    const code = await exitCodeOf(process);
    if (code !== 0) { failJob(job, ErrorCode.DOWNLOAD_FAILED, 'Download failed. The content may be unavailable.'); return; }

    if (!job.transitionTo(JobStatus.PROCESSING)) return;
    job.stage = 'processing';
    job.progressPercent = -1;

    const finalFile = await postProcess(job, dir, outBase, chosen, container);
    if (!finalFile) { failJob(job, ErrorCode.PROCESSING_FAILED, 'Processing failed. Please try again.'); return; }

    const problem = await validate(finalFile, chosen.type === 'VIDEO', true);
    if (problem) { console.error(`[${job.jobId}] output validation failed: ${problem}`); failJob(job, ErrorCode.FILE_VALIDATION_FAILED, "The generated file couldn't be verified. Please try again."); return; }

    if (fs.statSync(finalFile).size > CONFIG.maxFileSizeBytes) { failJob(job, ErrorCode.FILE_VALIDATION_FAILED, 'This file is too large.'); return; }

    job.outputFile = finalFile;
    job.outputFilename = sanitizeFilename(media.title) + '.' + finalExtension(container);
    if (!job.transitionTo(JobStatus.COMPLETED)) return;
    job.stage = 'ready';
    job.progressPercent = 100;
    console.log(`[${job.jobId}] COMPLETED size=${fs.statSync(finalFile).size}`);
  } catch (e) {
    if (!(e instanceof AppError && e.code === ErrorCode.CANCELLED))
      failJob(job, e instanceof AppError ? e.code : ErrorCode.DOWNLOAD_FAILED, e.message || 'Something went wrong. Please try again.');
  } finally {
    if (process && !process.killed) killTree(process);
    job.process = null;
  }
}

function buildYtDlpArgs(media, chosen, outFile) {
  if (!/^[A-Za-z0-9+._-]{1,64}$/.test(chosen.formatId))
    throw new AppError(ErrorCode.FORMAT_UNAVAILABLE, 'Invalid format identifier.');
  return [CONFIG.ytdlpBinary, '--no-playlist', '-f', chosen.formatId, '--merge-output-format', 'mp4', '-o', outFile, media.sourceUrl];
}

async function postProcess(job, dir, downloaded, chosen, container) {
  if (container === 'mp3') {
    const mp3 = path.join(dir, 'output.mp3');
    return (await extractAudioToMp3(downloaded, mp3)) ? mp3 : null;
  }
  if (container === 'mp4' && fs.existsSync(downloaded) && fs.statSync(downloaded).size > 0) return downloaded;
  const conv = path.join(dir, 'output.' + container);
  return (await convertToFile(downloaded, container, conv)) ? conv : null;
}

const YT_PROGRESS = /\[download\]\s+([0-9]+(?:\.[0-9]+)?)%\s+of\s+(?:~\s*)?([0-9]*\.?[0-9]+)([KMGT]?i?B)?\s+at\s+([0-9]*\.?[0-9]+)([KMGT]?i?B)\/s(?:\s+ETA\s+([0-9:]+))?/;

function onProgressLine(job, line) {
  const m = YT_PROGRESS.exec(line);
  if (!m) return;
  const pct = parseFloat(m[1]);
  const total = parseSize(m[2], m[3]);
  const speed = parseSize(m[4], m[5]);
  job.progressPercent = Math.round(pct);
  if (total > 0) { job.totalBytes = total; job.downloadedBytes = Math.round(total * pct / 100); }
  job.speedBytesPerSec = speed;
  if (m[6]) job.etaSeconds = parseHhMmSs(m[6]);
  else if (speed > 0 && total > 0) job.etaSeconds = Math.max(0, Math.floor((total - job.downloadedBytes) / speed));
  job.touch();
}

function waitForOrCancelled(p, job) {
  return new Promise(resolve => {
    const check = () => {
      if (job.status === JobStatus.CANCELLED) { killTree(p); resolve(); return; }
      if (p.exitCode != null) { resolve(); return; }
      setTimeout(check, 250);
    };
    check();
  });
}

function exitCodeOf(p) {
  return new Promise(resolve => {
    if (p.exitCode != null) return resolve(p.exitCode);
    p.on('close', c => resolve(c ?? -1));
  });
}

function failJob(job, code, msg) {
  if (job.transitionTo(JobStatus.FAILED)) { job.errorCode = code; job.stage = 'failed'; console.warn(`[${job.jobId}] FAILED code=${code}: ${msg}`); }
}

function normalizeContainer(c, chosen) {
  if (!c) return 'mp4';
  const lc = String(c).trim().toLowerCase();
  return ['mp4', 'webm', 'mkv', 'mp3'].includes(lc) ? lc : null;
}
function finalExtension(c) { return c === 'mp3' ? 'mp3' : c; }

export function sanitizeFilename(name) {
  if (!name || !String(name).trim()) return 'media';
  let s = String(name).replace(/[\\/:*?"<>|]/g, '_').replace(/\.\./g, '_').trim();
  if (!s) return 'media';
  if (s.length > 120) s = s.slice(0, 120);
  return s;
}

function parseSize(num, unit) {
  let v = parseFloat(num); const u = (unit || '').toUpperCase();
  if (u.startsWith('T')) v *= 1024 ** 4; else if (u.startsWith('G')) v *= 1024 ** 3;
  else if (u.startsWith('M')) v *= 1024 ** 2; else if (u.startsWith('K')) v *= 1024;
  return Math.round(v);
}
function parseHhMmSs(s) {
  const parts = s.split(':').map(Number);
  if (parts.length === 3) return parts[0] * 3600 + parts[1] * 60 + parts[2];
  if (parts.length === 2) return parts[0] * 60 + parts[1];
  return 0;
}
