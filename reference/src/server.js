// QuickFetch reference API (mirrors the Spring Boot controllers + GlobalExceptionHandler).
import express from 'express';
import fs from 'node:fs';
import path from 'node:path';
import { ok, err, AppError, ErrorCode } from './errors.js';
import { CONFIG } from './config.js';
import { analyze } from './service/mediaService.js';
import { createDownload } from './service/downloadService.js';
import { jobStore, mediaStore } from './repository/store.js';
import { JobStatus } from './model/downloadJob.js';
import { recoverOnStartup, startCleanupLoop } from './service/cleanupService.js';
import { submitFeedback } from './service/feedbackService.js';

const app = express();
app.use(express.json());
app.use((req, res, next) => {
  res.setHeader('Access-Control-Allow-Origin', req.headers.origin || '*');
  res.setHeader('Access-Control-Allow-Methods', 'GET, POST, OPTIONS');
  res.setHeader('Access-Control-Allow-Headers', 'Content-Type');
  if (req.method === 'OPTIONS') return res.sendStatus(204);
  next();
});

function clientKey(req) {
  const fwd = req.headers['x-forwarded-for'];
  return (fwd ? String(fwd).split(',')[0].trim() : req.socket.remoteAddress) || 'unknown';
}

// Map an AppError to its HTTP status (mirrors GlobalExceptionHandler).
const STATUS_BY_CODE = {
  [ErrorCode.INVALID_URL]: 400,
  [ErrorCode.UNSUPPORTED_PLATFORM]: 400,
  [ErrorCode.FORMAT_UNAVAILABLE]: 400,
  [ErrorCode.PREMIUM_REQUIRED]: 403,
  [ErrorCode.RATE_LIMITED]: 429,
  [ErrorCode.TOO_MANY_ACTIVE_DOWNLOADS]: 409,
  [ErrorCode.JOB_NOT_FOUND]: 404,
  [ErrorCode.JOB_EXPIRED]: 410,
  [ErrorCode.SERVER_BUSY]: 503,
};

function handle(errObj) {
  if (errObj instanceof AppError) {
    return { status: STATUS_BY_CODE[errObj.code] || 422, body: err(errObj.code, errObj.message) };
  }
  console.error('[unhandled]', errObj);
  return { status: 500, body: err(ErrorCode.INTERNAL_ERROR, 'Something went wrong on our side. Please try again.') };
}

app.get('/api/v1/health', (_req, res) => res.json(ok({ status: 'UP' })));

app.post('/api/v1/media/analyze', async (req, res) => {
  try {
    const url = typeof req.body?.url === 'string' ? req.body.url.trim() : '';
    if (!url) throw new AppError(ErrorCode.INVALID_URL, 'Please enter a media URL.');
    const info = await analyze(url, clientKey(req));
    // Strip server-only fields before responding.
    const { sourceUrl, ...publicInfo } = info;
    res.json(ok(publicInfo));
  } catch (e) { const h = handle(e); res.status(h.status).json(h.body); }
});

app.post('/api/v1/downloads', (req, res) => {
  try {
    const { mediaId, formatId, quality, container } = req.body || {};
    if (!mediaId || !formatId) throw new AppError(ErrorCode.FORMAT_UNAVAILABLE, 'Missing media or format selection.');
    const job = createDownload(String(mediaId), String(formatId), quality ?? null, container ?? null, clientKey(req));
    res.status(202).json(ok({ jobId: job.jobId, status: job.status }));
  } catch (e) { const h = handle(e); res.status(h.status).json(h.body); }
});

function statusPayload(job) {
  const media = mediaStore.get(job.mediaId);
  const chosen = media?.formats.find(f => f.formatId === job.formatId);
  return {
    jobId: job.jobId,
    status: job.status,
    stage: job.stage,
    progressPercent: job.progressPercent,
    downloadedBytes: job.downloadedBytes,
    totalBytes: job.totalBytes,
    speedBytesPerSec: job.speedBytesPerSec,
    etaSeconds: job.etaSeconds,
    outputFilename: job.outputFilename,
    errorCode: job.errorCode,
    errorMessage: job.status === JobStatus.FAILED ? friendlyMessage(job.errorCode) : null,
    downloadable: job.status === JobStatus.COMPLETED && !!job.outputFile && fs.existsSync(job.outputFile || ''),
    formatLabel: chosen ? `${chosen.quality || 'auto'}${chosen.type === 'AUDIO' ? '' : ''}` : null,
  };
}

function friendlyMessage(code) {
  switch (code) {
    case ErrorCode.DOWNLOAD_FAILED: return 'Download failed. The content may be unavailable.';
    case ErrorCode.PROCESSING_FAILED: return 'Processing failed. Please try again.';
    case ErrorCode.FILE_VALIDATION_FAILED: return "The generated file couldn't be verified. Please try again.";
    case ErrorCode.CANCELLED: return 'Download cancelled.';
    default: return 'Something went wrong. Please try again.';
  }
}

app.get('/api/v1/downloads/:jobId', (req, res) => {
  const job = jobStore.get(req.params.jobId);
  if (!job) return res.status(404).json(err(ErrorCode.JOB_NOT_FOUND, 'This download no longer exists.'));
  res.json(ok(statusPayload(job)));
});

app.post('/api/v1/downloads/:jobId/cancel', (req, res) => {
  const job = jobStore.get(req.params.jobId);
  if (!job) return res.status(404).json(err(ErrorCode.JOB_NOT_FOUND, 'This download no longer exists.'));
  if (![JobStatus.QUEUED, JobStatus.DOWNLOADING, JobStatus.PROCESSING].includes(job.status))
    return res.status(409).json(err(ErrorCode.CANCELLED, 'This download has already finished.'));
  job.transitionTo(JobStatus.CANCELLED);
  job.stage = 'cancelled';
  if (job.process) { /* killTree happens in runJob's finally */ }
  res.json(ok({ jobId: job.jobId, status: job.status }));
});

app.get('/api/v1/downloads/:jobId/file', (req, res) => {
  const job = jobStore.get(req.params.jobId);
  if (!job) return res.status(404).json(err(ErrorCode.JOB_NOT_FOUND, 'This download no longer exists.'));
  if (job.status === JobStatus.EXPIRED) return res.status(410).json(err(ErrorCode.JOB_EXPIRED, 'This file expired. Please download it again.'));
  if (job.status !== JobStatus.COMPLETED || !job.outputFile || !fs.existsSync(job.outputFile))
    return res.status(409).json(err(ErrorCode.FORMAT_UNAVAILABLE, 'The file is not ready yet.'));
  const ext = (job.outputFilename || 'file').split('.').pop().toLowerCase();
  const mime = { mp4: 'video/mp4', webm: 'video/webm', mkv: 'video/x-matroska', mp3: 'audio/mpeg' }[ext] || 'application/octet-stream';
  res.setHeader('Content-Type', mime);
  res.setHeader('Content-Disposition', `attachment; filename="${encodeURIComponent(job.outputFilename)}"`);
  res.sendFile(path.resolve(job.outputFile));
});

app.post('/api/v1/feedback', (req, res) => {
  try {
    const { jobId, rating, comment } = req.body || {};
    res.json(ok(submitFeedback({ jobId: jobId ?? null, rating: rating ?? null, comment: comment ?? null })));
  } catch (e) { const h = handle(e); res.status(h.status).json(h.body); }
});

const PORT = parseInt(process.env.PORT || '8787', 10);
recoverOnStartup();
startCleanupLoop();
app.listen(PORT, () => console.log(`QuickFetch reference API listening on :${PORT}`));
