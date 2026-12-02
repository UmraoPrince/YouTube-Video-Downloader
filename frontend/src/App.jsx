import { useCallback, useEffect, useRef, useState } from 'react';
import UrlInput from './components/UrlInput.jsx';
import MediaPreview from './components/MediaPreview.jsx';
import FormatSelector from './components/FormatSelector.jsx';
import DownloadPanel from './components/DownloadPanel.jsx';
import FeedbackPanel from './components/FeedbackPanel.jsx';
import MediaPlayer from './components/MediaPlayer.jsx';
import { api } from './services/api.js';
import { UiState } from './stateMachine.js';

export default function App() {
  const [mode, setMode] = useState('downloader'); // 'downloader' | 'player'
  const [ui, setUi] = useState(UiState.IDLE);
  const [media, setMedia] = useState(null);
  const [format, setFormat] = useState(null);
  const [container, setContainer] = useState('mp4');
  const [error, setError] = useState(null);
  const [pendingJobId, setPendingJobId] = useState(null);

  // Direct URL / Local File player state
  const [directUrl, setDirectUrl] = useState('');
  const [playerSrc, setPlayerSrc] = useState(null);
  const [playerTitle, setPlayerTitle] = useState('');
  const [playerAudio, setPlayerAudio] = useState(false);
  const objectUrlRef = useRef(null);
  const fileInputRef = useRef(null);

  useEffect(() => {
    return () => {
      if (objectUrlRef.current) URL.revokeObjectURL(objectUrlRef.current);
    };
  }, []);

  const analyze = useCallback(async (url) => {
    setUi(UiState.ANALYZING);
    setError(null);
    try {
      const info = await api.analyze(url);
      setMedia(info);
      const bestFreeVideo = info.formats.find((f) => !f.premium && f.type === 'VIDEO')
        || info.formats.find((f) => !f.premium)
        || null;
      setFormat(bestFreeVideo);
      setContainer(bestFreeVideo?.type === 'AUDIO' ? 'mp3' : 'mp4');
      setUi(UiState.READY);
    } catch (e) {
      setError(e.message);
      setUi(UiState.ERROR);
    }
  }, []);

  const reset = useCallback(() => {
    setUi(UiState.IDLE);
    setMedia(null);
    setFormat(null);
    setContainer('mp4');
    setError(null);
    setPendingJobId(null);
  }, []);

  const isPlatformLink = (value) => {
    try {
      const host = new URL(value).hostname.toLowerCase().replace(/^www\./, '');
      return ['youtube.com', 'youtu.be', 'music.youtube.com', 'instagram.com', 'facebook.com', 'fb.watch', 'fb.com']
        .some((d) => host === d || host.endsWith('.' + d));
    } catch {
      return false;
    }
  };

  const playDirectUrl = (e) => {
    e.preventDefault();
    const trimmed = directUrl.trim();
    if (!trimmed) return;
    if (isPlatformLink(trimmed)) {
      setMode('downloader');
      analyze(trimmed);
      return;
    }
    if (objectUrlRef.current) {
      URL.revokeObjectURL(objectUrlRef.current);
      objectUrlRef.current = null;
    }
    setPlayerSrc(trimmed);
    setPlayerTitle(trimmed);
    setPlayerAudio(/\.(mp3|m4a|wav|ogg|aac)(\?|$)/i.test(trimmed));
  };

  const onLocalFile = (e) => {
    const file = e.target.files?.[0];
    if (!file) return;
    if (objectUrlRef.current) URL.revokeObjectURL(objectUrlRef.current);
    const url = URL.createObjectURL(file);
    objectUrlRef.current = url;
    setPlayerSrc(url);
    setPlayerTitle(file.name);
    setPlayerAudio(file.type.startsWith('audio/'));
  };

  return (
    <main className="app">
      <header className="brand">
        <h1>QuickFetch · Prince Media</h1>
        <p>Download up to 1080p or play videos directly in browser.</p>
      </header>

      <nav className="mode-tabs" aria-label="App mode">
        <button
          type="button"
          className={mode === 'downloader' ? 'active' : ''}
          onClick={() => setMode('downloader')}
        >
          Downloader (YouTube / IG / FB)
        </button>
        <button
          type="button"
          className={mode === 'player' ? 'active' : ''}
          onClick={() => setMode('player')}
        >
          Video Player (URL / Local File)
        </button>
      </nav>

      {mode === 'downloader' && (
        <>
          <UrlInput onAnalyze={analyze} busy={ui === UiState.ANALYZING} />

          {ui === UiState.ERROR && error && (
            <div className="error-box" role="alert">
              <p>{error}</p>
              <button className="secondary" onClick={reset}>Try another link</button>
            </div>
          )}

          {media && ui !== UiState.IDLE && (
            <>
              <MediaPreview media={media} />

              {ui === UiState.READY && (
                <section className="choose">
                  <FormatSelector
                    formats={media.formats}
                    selected={format}
                    onSelect={(f) => {
                      setFormat(f);
                      setContainer(f.type === 'AUDIO' ? 'mp3' : container === 'mp3' ? 'mp4' : container);
                    }}
                    container={container}
                    onContainerChange={setContainer}
                  />
                  <button
                    className="primary big"
                    disabled={!format}
                    onClick={() => setUi(UiState.STARTING_DOWNLOAD)}
                  >
                    {format
                      ? `Download ${format.quality} (${container.toUpperCase()})`
                      : 'Select a quality'}
                  </button>
                </section>
              )}

              {(ui === UiState.STARTING_DOWNLOAD ||
                 ui === UiState.DOWNLOADING ||
                 ui === UiState.PROCESSING ||
                 ui === UiState.COMPLETED ||
                 ui === UiState.CANCELLED) && format && (
                <DownloadPanel
                  key={`${media.mediaId}-${format.formatId}-${container}`}
                  media={media}
                  format={format}
                  container={container}
                  onFinished={(completedJobId) => {
                    if (completedJobId) setPendingJobId(completedJobId);
                    reset();
                  }}
                />
              )}
            </>
          )}

          {ui === UiState.IDLE && pendingJobId && (
            <FeedbackPanel jobId={pendingJobId} onDismiss={reset} />
          )}
        </>
      )}

      {mode === 'player' && (
        <section className="player-section">
          <form className="url-input" onSubmit={playDirectUrl}>
            <input
              type="url"
              placeholder="Paste direct .mp4 / .webm / audio URL…"
              value={directUrl}
              onChange={(e) => setDirectUrl(e.target.value)}
            />
            <button type="submit" className="primary" disabled={!directUrl.trim()}>
              Play URL
            </button>
          </form>

          <div className="local-picker">
            <input
              ref={fileInputRef}
              type="file"
              accept="video/*,audio/*"
              className="visually-hidden"
              onChange={onLocalFile}
            />
            <button
              type="button"
              className="secondary big"
              onClick={() => fileInputRef.current?.click()}
            >
              Open Local Video / Audio File
            </button>
          </div>

          <MediaPlayer
            src={playerSrc}
            title={playerTitle}
            isAudio={playerAudio}
            onClose={() => setPlayerSrc(null)}
          />
        </section>
      )}

      <footer className="foot">
        Works with public YouTube, Instagram and Facebook links. Free up to 1080p.
      </footer>
    </main>
  );
}
