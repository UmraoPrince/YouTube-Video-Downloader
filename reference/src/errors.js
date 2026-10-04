// Controlled application errors (mirrors AppErrorCode). Every failure maps to one of these.
export const ErrorCode = {
  INVALID_URL: 'INVALID_URL',
  UNSUPPORTED_PLATFORM: 'UNSUPPORTED_PLATFORM',
  CONTENT_UNAVAILABLE: 'CONTENT_UNAVAILABLE',
  PRIVATE_CONTENT: 'PRIVATE_CONTENT',
  FORMAT_UNAVAILABLE: 'FORMAT_UNAVAILABLE',
  PREMIUM_REQUIRED: 'PREMIUM_REQUIRED',
  RATE_LIMITED: 'RATE_LIMITED',
  TOO_MANY_ACTIVE_DOWNLOADS: 'TOO_MANY_ACTIVE_DOWNLOADS',
  DOWNLOAD_FAILED: 'DOWNLOAD_FAILED',
  PROCESSING_FAILED: 'PROCESSING_FAILED',
  FILE_VALIDATION_FAILED: 'FILE_VALIDATION_FAILED',
  JOB_NOT_FOUND: 'JOB_NOT_FOUND',
  JOB_EXPIRED: 'JOB_EXPIRED',
  CANCELLED: 'CANCELLED',
  SERVER_BUSY: 'SERVER_BUSY',
  INTERNAL_ERROR: 'INTERNAL_ERROR',
};

export class AppError extends Error {
  constructor(code, message, transient = false) {
    super(message);
    this.code = code;
    this.transient = transient;
  }
}

export function ok(data) { return { success: true, data }; }
export function err(code, message) { return { success: false, error: { code, message } }; }
