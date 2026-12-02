// Centralized configuration (mirrors backend application.yml). No magic numbers in logic.
export const CONFIG = {
  storageDir: process.env.QF_STORAGE_DIR || '/tmp/quickfetch-ref',
  freeMaxHeight: parseInt(process.env.QF_FREE_MAX_HEIGHT || '1080', 10),
  maxActiveJobsPerClient: 2,
  maxConcurrentWorkers: 2,
  maxRequestsPerMinutePerClient: 10,
  maxFileSizeBytes: 2 * 1024 * 1024 * 1024,
  maxMediaDurationSeconds: 3600,
  processTimeoutMs: 900_000,
  metadataTimeoutMs: 60_000,
  completedJobRetentionMs: 15 * 60 * 1000,
  maxRetries: 2,
  ytdlpBinary: process.env.QF_YTDLP || 'yt-dlp',
  ffmpegBinary: process.env.QF_FFMPEG || 'ffmpeg',
  ffprobeBinary: process.env.QF_FFPROBE || 'ffprobe',
};
