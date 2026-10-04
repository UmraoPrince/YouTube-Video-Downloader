// Centralized platform detection (mirrors PlatformDetector.java).
export const Platform = {
  YOUTUBE: 'YOUTUBE',
  INSTAGRAM: 'INSTAGRAM',
  FACEBOOK: 'FACEBOOK',
  OTHER_SUPPORTED: 'OTHER_SUPPORTED',
  UNSUPPORTED: 'UNSUPPORTED',
};

const HOSTS = [
  ['youtube.com', Platform.YOUTUBE],
  ['youtu.be', Platform.YOUTUBE],
  ['music.youtube.com', Platform.YOUTUBE],
  ['instagram.com', Platform.INSTAGRAM],
  ['facebook.com', Platform.FACEBOOK],
  ['fb.watch', Platform.FACEBOOK],
  ['fb.com', Platform.FACEBOOK],
];

export function detectPlatform(url) {
  let host = url.hostname.toLowerCase();
  if (host.startsWith('www.')) host = host.slice(4);
  for (const [h, p] of HOSTS) if (host === h) return p;
  for (const [h, p] of HOSTS) if (host.endsWith('.' + h)) return p;
  return Platform.UNSUPPORTED;
}
