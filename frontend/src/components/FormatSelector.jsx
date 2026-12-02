import { useState } from 'react';

function fmtSize(bytes) {
  if (!bytes || bytes <= 0) return null;
  const mb = bytes / (1024 * 1024);
  return mb >= 1024 ? `${(mb / 1024).toFixed(1)} GB` : `${mb.toFixed(0)} MB`;
}

export default function FormatSelector({ formats, selected, onSelect, container, onContainerChange }) {
  const [tab, setTab] = useState('video');
  const list = formats.filter((f) => (tab === 'audio' ? f.type === 'AUDIO' : f.type === 'VIDEO'));

  const switchTab = (nextTab) => {
    setTab(nextTab);
    const nextList = formats.filter((f) => (nextTab === 'audio' ? f.type === 'AUDIO' : f.type === 'VIDEO'));
    const firstUnlocked = nextList.find((f) => !f.premium) || null;
    if (firstUnlocked) {
      onSelect(firstUnlocked);
      onContainerChange?.(nextTab === 'audio' ? 'mp3' : 'mp4');
    }
  };

  const containerOptions = tab === 'audio' ? ['mp3'] : ['mp4', 'mkv', 'webm'];

  return (
    <div className="format-selector">
      <div className="tabs" role="tablist">
        <button
          type="button"
          role="tab"
          aria-selected={tab === 'video'}
          className={tab === 'video' ? 'active' : ''}
          onClick={() => switchTab('video')}
        >
          Video
        </button>
        <button
          type="button"
          role="tab"
          aria-selected={tab === 'audio'}
          className={tab === 'audio' ? 'active' : ''}
          onClick={() => switchTab('audio')}
        >
          Audio
        </button>
      </div>

      <ul className="formats" role="listbox" aria-label="Available qualities">
        {list.length === 0 && <li className="empty">No options in this tab.</li>}
        {list.map((f) => {
          const locked = !!f.premium;
          const isSel = selected?.formatId === f.formatId;
          return (
            <li key={f.formatId}>
              <button
                type="button"
                role="option"
                aria-selected={isSel}
                disabled={locked}
                className={`opt ${isSel ? 'selected' : ''} ${locked ? 'locked' : ''}`}
                onClick={() => !locked && onSelect(f)}
              >
                <span className="q">{f.quality || 'auto'}</span>
                <span className="detail">
                  {(f.extension || '').toUpperCase()}
                  {f.fps && Number(f.fps) > 30 ? ` · ${f.fps}fps` : ''}
                  {fmtSize(f.estimatedSize) ? ` · ${fmtSize(f.estimatedSize)}` : ''}
                </span>
                {locked && (
                  <span className="badge" title="Premium quality">
                    Premium
                  </span>
                )}
              </button>
            </li>
          );
        })}
      </ul>

      <div className="container-row">
        <span className="container-label">Output format:</span>
        <div className="container-pills">
          {containerOptions.map((c) => (
            <button
              key={c}
              type="button"
              className={`pill ${container === c ? 'active' : ''}`}
              onClick={() => onContainerChange?.(c)}
            >
              {c.toUpperCase()}
            </button>
          ))}
        </div>
      </div>

      {formats.some((f) => f.premium) && (
        <p className="lock-note">Qualities above 1080p require Premium.</p>
      )}
    </div>
  );
}
