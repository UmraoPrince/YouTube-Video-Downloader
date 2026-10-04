// Sliding-window-per-minute rate limiter (mirrors RateLimiter.java).
import { CONFIG } from '../config.js';

const windows = new Map(); // clientKey -> {startMs, count}

export function tryAcquire(clientKey) {
  if (!clientKey) return true;
  const now = Date.now();
  let w = windows.get(clientKey);
  if (!w || now - w.startMs > 60_000) { w = { startMs: now, count: 0 }; windows.set(clientKey, w); }
  w.count += 1;
  return w.count <= CONFIG.maxRequestsPerMinutePerClient;
}
