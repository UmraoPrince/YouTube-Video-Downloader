// yt-dlp metadata extractor (mirrors YtDlpExtractor.java). Uses -J, no download.
import fs from 'node:fs';
import { CONFIG } from '../config.js';
import { AppError, ErrorCode } from '../errors.js';
import { run } from '../util/safeProcess.js';

export async function extractMetadata(url) {
  const args = [
    CONFIG.ytdlpBinary,
    '--no-playlist',
    '--dump-single-json',
    '--skip-download',
    '--no-warnings',
    '--extractor-args',
    'youtube:player_client=android,web',
    url
  ];
  const tmpDir = `${CONFIG.storageDir}/meta`;
  fs.mkdirSync(tmpDir, { recursive: true });

  let res;
  try {
    res = await run(args, tmpDir, CONFIG.metadataTimeoutMs);
  } catch (e) {
    if (String(e.message).includes('PROCESS_TIMEOUT'))
      throw new AppError(ErrorCode.CONTENT_UNAVAILABLE, 'Analysis timed out. Please try again.', true);
    throw new AppError(ErrorCode.CONTENT_UNAVAILABLE, "We couldn't analyze this media right now.", true, e);
  }

  if (res.exitCode !== 0) throw mapFailure(res.stderr);
  return parseJson(res.stdout);
}

function mapFailure(stderr) {
  const s = (stderr || '').toLowerCase();
  if (s.includes('private') || s.includes('login') || s.includes('sign in') || (s.includes('age') && s.includes('restrict')))
    return new AppError(ErrorCode.PRIVATE_CONTENT, 'This content requires login or is restricted.');
  if (s.includes('http error 403') || s.includes('http error 404') || s.includes('not found') || s.includes('unable to download webpage'))
    return new AppError(ErrorCode.CONTENT_UNAVAILABLE, "This media isn't available right now.");
  return new AppError(ErrorCode.CONTENT_UNAVAILABLE, "We couldn't access this media right now. It may be unavailable or unsupported.", true);
}

function parseJson(json) {
  const root = JSON.parse(json);
  const title = root.title ?? null;
  const thumbnail = root.thumbnail ?? null;
  const durationSec = root.duration != null ? Math.round(root.duration) : null;

  const formats = [];
  for (const f of root.formats || []) {
    const hasVideo = !!f.vcodec && f.vcodec !== 'none';
    const hasAudio = !!f.acodec && f.acodec !== 'none';
    const height = f.height ?? null;
    const width = f.width ?? null;
    const ext = f.ext ?? null;
    const filesize = f.filesize ?? f.filesize_approx ?? null;
    const id = f.format_id ?? null;
    const fps = f.fps ?? null;
    if (!id) continue;

    let type, quality;
    if (hasVideo && hasAudio) { type = 'VIDEO'; quality = height ? height + 'p' : null; }
    else if (hasVideo) { type = 'VIDEO'; quality = height ? height + 'p' : null; }
    else if (hasAudio) { type = 'AUDIO'; quality = 'audio'; }
    else continue;

    formats.push({ formatId: id, type, extension: ext, width, height, quality, hasVideo, hasAudio, estimatedSize: filesize, premium: false, fps });
  }
  return { title, thumbnail, durationSeconds: durationSec, rawFormats: formats };
}
