// Analyze orchestration (mirrors MediaService.java): validate -> detect -> extract -> normalize -> policy -> cache.
import crypto from 'node:crypto';
import { AppError, ErrorCode } from '../errors.js';
import { CONFIG } from '../config.js';
import { validateAndResolve } from '../validation/urlValidator.js';
import { detectPlatform, Platform } from '../validation/platformDetector.js';
import { extractMetadata } from '../extractor/ytDlpExtractor.js';
import { normalize } from '../validation/formatNormalizer.js';
import { isPremiumLocked, AccessLevel } from '../policy/accessPolicy.js';
import { tryAcquire } from '../policy/rateLimiter.js';
import { mediaStore } from '../repository/store.js';

const CACHE_TTL_MS = 5 * 60 * 1000;
const cache = new Map(); // urlHash -> {info, expiresAt}

function sha256(s) { return crypto.createHash('sha256').update(s).digest('hex'); }
function normalizeUrl(u) {
  let s = `${u.protocol}//${u.hostname.toLowerCase()}`;
  if (u.port) s += ':' + u.port;
  if (u.pathname && u.pathname !== '/') s += u.pathname;
  if (u.search) s += u.search;
  return s;
}

export async function analyze(rawUrl, clientKey) {
  if (!tryAcquire(clientKey)) throw new AppError(ErrorCode.RATE_LIMITED, 'Too many requests. Please slow down.');

  const uri = await validateAndResolve(rawUrl);
  const platform = detectPlatform(uri);
  if (platform === Platform.UNSUPPORTED)
    throw new AppError(ErrorCode.UNSUPPORTED_PLATFORM, "This platform isn't supported yet. Try a YouTube, Instagram or Facebook link.");

  const key = sha256(normalizeUrl(uri));
  const hit = cache.get(key);
  const now = Date.now();
  if (hit && hit.expiresAt > now) { mediaStore.set(hit.info.mediaId, hit.info); return hit.info; }

  const result = await extractWithRetry(uri.href, platform);
  const formats = normalize(result.rawFormats);
  for (const f of formats) {
    f.premium = f.type === 'VIDEO' && f.height != null && isPremiumLocked(f.height, AccessLevel.FREE);
  }

  const info = {
    mediaId: 'M-' + crypto.randomUUID(),
    platform,
    title: result.title,
    thumbnail: result.thumbnail,
    duration: result.durationSeconds,
    formats,
    createdAtEpochMs: now,
    sourceUrl: uri.href, // server-side only
  };
  mediaStore.set(info.mediaId, info);
  cache.set(key, { info, expiresAt: now + CACHE_TTL_MS });
  return info;
}

async function extractWithRetry(url, platform) {
  let attempt = 0;
  for (;;) {
    try { return await extractMetadata(url); }
    catch (e) {
      if (e instanceof AppError && e.transient && attempt < CONFIG.maxRetries) {
        attempt++;
        await new Promise(r => setTimeout(r, 500 * attempt));
        continue;
      }
      throw e;
    }
  }
}
