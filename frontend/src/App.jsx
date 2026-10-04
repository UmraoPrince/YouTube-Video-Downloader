import { useCallback, useState } from 'react';
import UrlInput from './components/UrlInput.jsx';
import MediaPreview from './components/MediaPreview.jsx';
import FormatSelector from './components/FormatSelector.jsx';
import DownloadPanel from './components/DownloadPanel.jsx';
import FeedbackPanel from './components/FeedbackPanel.jsx';
import { api } from './services/api.js';
import { UiState } from './stateMachine.js';

export default function App() {
  const [ui, setUi] = useState(UiState.IDLE);
  const [media, setMedia] = useState(null);
  const [format, setFormat] = useState(null);
  const [error, setError] = useState(null);
  const [pendingJobId, setPendingJobId] = useState(null); // completed job awaiting feedback dismissal

  const analyze = useCallback(async (url) => {
    setUi(UiState.ANALYZING);
    setError(null);
    try {
      const info = await api.analyze(url);
      setMedia(info);
      setFormat(info.formats.find((f) => !f.premium && f.type === 'VIDEO') || null);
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
    setError(null);
    setPendingJobId(null);
  }, []);

  return (
    <main className="app">
      <header className="brand">
        <h1>QuickFetch</h1>
        <p>Paste a link. Get the file.</p>
      </header>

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
              <FormatSelector formats={media.formats} selected={format} onSelect={setFormat} />
              <button
                className="primary big"
                disabled={!format}
                onClick={() => setUi(UiState.STARTING_DOWNLOAD)}
              >
                {format ? `Download ${format.quality}` : 'Select a quality'}
              </button>
            </section>
          )}

          {(ui === UiState.STARTING_DOWNLOAD ||
             ui === UiState.DOWNLOADING ||
             ui === UiState.PROCESSING ||
             ui === UiState.COMPLETED ||
             ui === UiState.CANCELLED) && format && (
            <DownloadPanel
              key={`${media.mediaId}-${format.formatId}`}
              media={media}
              format={format}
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

      <footer className="foot">
        Works with public YouTube, Instagram and Facebook links. Free up to 720p.
      </footer>
    </main>
  );
}
