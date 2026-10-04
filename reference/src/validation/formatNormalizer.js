// Normalizes raw extractor formats, dedupes by height, never fabricates (mirrors FormatNormalizer.java).
export function qualityLabel(height) {
  if (height == null || height <= 0) return null;
  return height + 'p';
}

function isBetterVideo(cand, cur) {
  const cMp4 = cand.extension === 'mp4', rMp4 = cur.extension === 'mp4';
  if (cMp4 !== rMp4) return cMp4;
  const cs = cand.estimatedSize ?? -1, rs = cur.estimatedSize ?? -1;
  if (cs !== rs) return cs > rs;
  const cBoth = cand.hasVideo && cand.hasAudio, rBoth = cur.hasVideo && cur.hasAudio;
  return cBoth && !rBoth;
}

export function normalize(rawFormats) {
  if (!rawFormats?.length) return [];
  const byHeight = new Map();
  const audioOptions = [];
  for (const f of rawFormats) {
    if (!f.type) continue;
    if (f.type === 'AUDIO') { audioOptions.push(f); continue; }
    const h = f.height;
    if (h == null || h <= 0) continue;
    const existing = byHeight.get(h);
    if (!existing || isBetterVideo(f, existing)) byHeight.set(h, f);
  }
  const result = [...byHeight.values()].sort((a, b) => b.height - a.height);
  for (const a of audioOptions) { a.quality = 'audio'; a.type = 'AUDIO'; result.push(a); }
  return result;
}
