import { useState } from 'react';

function fmtSize(bytes) {
  if (!bytes || bytes <= 0) return null;
  const mb = bytes / (1024 * 1024);
  return mb >= 1024 ? `${(mb / 1024).toFixed(1)} GB` : `${mb.toFixed(0)} MB`;
}

export default function FormatSelector({ formats, selected, onSelect }) {
  const [tab, setTab] = useState('video');
  const list = formats.filter((f) => (tab === 'audio' ? f.type === 'AUDIO' : f.type === 'VIDEO'));

  return (
    <div className="format-selector">
      <div className="tabs" role="tablist">
        <button
          role="tab"
          aria-selected={tab === 'video'}
          className={tab === 'video' ? 'active' : ''}
          onClick={() => setTab('video')}
        >
          Video
        </button>
        <button
          role="tab"
          aria-selected={tab === 'audio'}
          className={tab === 'audio' ? 'active' : ''}
          onClick={() => setTab('audio')}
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
                role="option"
                aria-selected={isSel}
                disabled={locked}
                className={`opt ${isSel ? 'selected' : ''} ${locked ? 'locked' : ''}`}
                onClick={() => !locked && onSelect(f)}
              >
                <span className="q">{f.quality || 'auto'}</span>
                <span className="detail">
                  {f.extension.toUpperCase()}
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
      {formats.some((f) => f.premium) && (
        <p className="lock-note">Qualities above 720p require Premium.</p>
      )}
    </div>
  );
}
