function formatDuration(sec) {
  if (sec == null) return null;
  const m = Math.floor(sec / 60);
  const s = sec % 60;
  return `${m}:${String(s).padStart(2, '0')}`;
}

export default function MediaPreview({ media }) {
  const dur = formatDuration(media.duration);
  return (
    <div className="media-preview">
      {media.thumbnail && (
        <img src={media.thumbnail} alt="" className="thumb" loading="lazy" />
      )}
      <div className="meta">
        <h2 className="title">{media.title || 'Untitled media'}</h2>
        <p className="sub">
          {media.platform}{dur ? ` · ${dur}` : ''}
        </p>
      </div>
    </div>
  );
}
