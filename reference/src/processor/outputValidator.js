// Output validation (mirrors OutputValidator.java). Exit code == 0 is NOT sufficient.
import fs from 'node:fs';
import { CONFIG } from '../config.js';
import { run } from '../util/safeProcess.js';

export async function validate(file, expectVideo, expectAudio) {
  if (!file || !fs.existsSync(file)) return 'output missing';
  const st = fs.statSync(file);
  if (!st.isFile()) return 'output not a file';
  if (st.size <= 0) return 'empty file';

  const ext = (file.split('.').pop() || '').toLowerCase();
  if (ext === 'mp3') return null; // non-empty + readable is enough for mp3

  const res = await run(
    [CONFIG.ffprobeBinary, '-v', 'error', '-show_entries', 'stream=codec_type', '-of', 'csv=p=0', file],
    CONFIG.storageDir, 60_000
  );
  if (res.exitCode !== 0) return 'ffprobe failed';
  const streams = res.stdout.toLowerCase();
  if (expectVideo && !streams.includes('video')) return 'missing video stream';
  if (expectAudio && !streams.includes('audio')) return 'missing audio stream';
  return null;
}
