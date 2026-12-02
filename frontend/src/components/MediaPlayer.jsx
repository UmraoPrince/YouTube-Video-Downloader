import { useState } from 'react';

function diagnoseError(src, isAudio) {
  if (isAudio) return 'Unable to play this audio in browser. You can still download the file.';
  const lower = (src || '').toLowerCase();
  if (lower.includes('youtube.com') || lower.includes('youtu.be')
      || lower.includes('instagram.com') || lower.includes('facebook.com') || lower.includes('fb.watch')) {
    return 'Platform webpage links cannot play directly in HTML5 <video>. Use the Downloader tab to analyze & play.';
  }
  if (lower.includes('.m3u8') || lower.includes('.mpd')) {
    return 'HLS (.m3u8) / DASH (.mpd) streams are not natively supported in this browser; play them in the Android Media3 app.';
  }
  return 'This video format/codec is not supported directly by your browser. You can still download the file.';
}

export default function MediaPlayer({ src, title, isAudio = false, onClose }) {
  const [failedSrc, setFailedSrc] = useState(null);

  if (!src) return null;

  const playError = failedSrc === src;

  return (
    <div className="player-card">
      <div className="player-head">
        <span className="player-title">{title || 'Media Player'}</span>
        {onClose && (
          <button type="button" className="ghost small" onClick={onClose}>
            Close
          </button>
        )}
      </div>

      {isAudio ? (
        <audio
          key={src}
          className="audio-el"
          src={src}
          controls
          preload="metadata"
          onError={() => setFailedSrc(src)}
        />
      ) : (
        <video
          key={src}
          className="video-el"
          src={src}
          controls
          playsInline
          preload="metadata"
          onError={() => setFailedSrc(src)}
        />
      )}

      {playError && <p className="player-err">{diagnoseError(src, isAudio)}</p>}
    </div>
  );
}
