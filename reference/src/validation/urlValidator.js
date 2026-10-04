// Authoritative server-side URL validation + SSRF guard (mirrors UrlValidator.java).
import dns from 'node:dns/promises';
import net from 'node:net';
import { AppError, ErrorCode } from '../errors.js';

const ALLOWED = new Set(['http', 'https']);
const MAX_LEN = 2048;

function isPrivate(ip) {
  if (ip === '::1' || ip === '::') return true;
  if (ip.startsWith('fe80')) return true; // link-local v6
  const v4 = ip.split('.').map(Number);
  if (v4.length !== 4) return false;
  const [a, b] = v4;
  if (a === 127) return true;            // loopback
  if (a === 10) return true;             // RFC1918
  if (a === 172 && b >= 16 && b <= 31) return true;
  if (a === 192 && b === 168) return true;
  if (a === 169 && b === 254) return true; // link-local
  if (a === 0) return true;              // anyLocal
  if (a >= 224) return true;             // multicast/reserved
  return false;
}

export async function validateAndResolve(raw) {
  if (!raw || !String(raw).trim()) throw new AppError(ErrorCode.INVALID_URL, 'Please enter a URL.');
  const url = String(raw).trim();
  if (url.length > MAX_LEN) throw new AppError(ErrorCode.INVALID_URL, 'URL is too long.');

  let u;
  try { u = new URL(url); } catch { throw new AppError(ErrorCode.INVALID_URL, 'Please enter a valid URL.'); }

  if (!ALLOWED.has(u.protocol.replace(':', '').toLowerCase()))
    throw new AppError(ErrorCode.INVALID_URL, 'Only HTTP(S) URLs are supported.');
  const host = u.hostname.toLowerCase();
  if (!host) throw new AppError(ErrorCode.INVALID_URL, 'Please enter a valid URL.');
  if (host === 'localhost') throw new AppError(ErrorCode.INVALID_URL, 'This address is not allowed.');

  let addrs;
  try { addrs = await dns.lookup(host, { all: true }); }
  catch { throw new AppError(ErrorCode.CONTENT_UNAVAILABLE, "We couldn't resolve that address.", true); }

  for (const a of addrs) {
    if (isPrivate(a.address)) throw new AppError(ErrorCode.INVALID_URL, 'This address is not allowed.');
  }
  return u;
}
