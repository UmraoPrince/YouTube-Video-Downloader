import { useState } from 'react';

export default function UrlInput({ onAnalyze, busy }) {
  const [url, setUrl] = useState('');

  const submit = (e) => {
    e.preventDefault();
    if (!busy && url.trim()) onAnalyze(url.trim());
  };

  return (
    <form className="url-input" onSubmit={submit} role="search">
      <label htmlFor="media-url" className="visually-hidden">Media URL</label>
      <input
        id="media-url"
        type="url"
        inputMode="url"
        placeholder="Paste a YouTube, Instagram or Facebook link…"
        value={url}
        onChange={(e) => setUrl(e.target.value)}
        disabled={busy}
        autoComplete="off"
        spellCheck="false"
      />
      <button type="submit" disabled={busy || !url.trim()}>
        {busy ? 'Analyzing…' : 'Analyze'}
      </button>
    </form>
  );
}
