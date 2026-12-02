import { useEffect, useRef, useState } from 'react';
import { api } from '../services/api.js';
import { UiState, uiStateFromJob } from '../stateMachine.js';
import MediaPlayer from './MediaPlayer.jsx';

function fmtBytes(n) {
  if (!n || n <= 0) return null;
  const mb = n / (1024 * 1024);
  return mb >= 1024 ? `${(mb / 1024).toFixed(1)} GB` : `${mb.toFixed(1)} MB`;
}
function fmtEta(sec) {
  if (sec == null || sec < 0) return null;
  const m = Math.floor(sec / 60);
  const s = sec % 60;
  return m > 0 ? `${m}m ${s}s` : `${s}s`;
}

export default function DownloadPanel({ media, format, container, onFinished }) {
  const [ui, setUi] = useState(UiState.STARTING_DOWNLOAD);
  const [job, setJob] = useState(null);
  const [error, setError] = useState(null);
  const [showPlayer, setShowPlayer] = useState(true);
  const pollRef = useRef(null);
  const startedRef = useRef(false); // duplicate-click guard (Section 22)

  const targetContainer = container || (format.type === 'AUDIO' ? 'mp3' : 'mp4');

  const triggerBrowserDownload = (url, filename) => {
    try {
      const link = document.createElement('a');
      link.href = url;
      if (filename) link.setAttribute('download', filename);
      link.style.display = 'none';
      document.body.appendChild(link);
      link.click();
      setTimeout(() => {
        if (document.body.contains(link)) document.body.removeChild(link);
      }, 2000);
    } catch {
      window.location.assign(url);
    }
  };

  const startPolling = (jobId) => {
    clearInterval(pollRef.current);
    pollRef.current = setInterval(async () => {
      try {
        const data = await api.getStatus(jobId);
        setJob(data);
        const next = uiStateFromJob(ui, data);
        if (next !== ui) setUi(next);
        if (['COMPLETED', 'FAILED', 'CANCELLED'].includes(data.status)) {
          clearInterval(pollRef.current);
          if (data.status === 'FAILED') {
            setError(data.errorMessage || 'Something went wrong.');
          } else if (data.status === 'COMPLETED') {
            setUi(UiState.COMPLETED);
            triggerBrowserDownload(api.fileUrl(data.jobId), data.outputFilename);
          }
        }
      } catch (e) {
        if (e.code === 'JOB_NOT_FOUND') {
          clearInterval(pollRef.current);
          setUi(UiState.ERROR);
          setError('This download no longer exists. Please try again.');
        }
      }
    }, 1000);
  };

  useEffect(() => {
    if (startedRef.current) return; // never start twice
    startedRef.current = true;
    (async () => {
      try {
        const res = await api.createDownload({
          mediaId: media.mediaId,
          formatId: format.formatId,
          quality: format.height ?? undefined,
          container: targetContainer,
        });
        setJob({ jobId: res.jobId, status: 'QUEUED' });
        startPolling(res.jobId);
      } catch (e) {
        setUi(UiState.ERROR);
        setError(e.message);
      }
    })();
    return () => clearInterval(pollRef.current);
  }, []);

  const cancel = async () => {
    if (!job) return;
    try { await api.cancel(job.jobId); } catch {}
  };

  const rawPct = job?.progressPercent ?? job?.progress;
  const pct = rawPct != null && rawPct >= 0 ? rawPct : null;
  const downloaded = job?.downloadedBytes ?? job?.downloaded;
  const total = job?.totalBytes ?? job?.total;
  const speedText = job?.speedBytesPerSec > 0 ? `${fmtBytes(job.speedBytesPerSec)}/s` : job?.speed;
  const active = ui === UiState.STARTING_DOWNLOAD || ui === UiState.DOWNLOADING || ui === UiState.PROCESSING;

  return (
    <div className="download-panel" aria-live="polite">
      {active && (
        <>
          <div className="stage-label">
            {ui === UiState.PROCESSING ? 'Merging / converting your file…' : 'Downloading…'}
          </div>
          <div className="bar" role="progressbar"
               aria-valuenow={pct ?? undefined} aria-valuemin={0} aria-valuemax={100}>
            <div className="fill" style={{ width: pct != null ? `${pct}%` : '100%' }} />
          </div>
          <p className="stats">
            {pct != null && <span>{pct}%</span>}
            {total > 0 && (
              <span>{fmtBytes(downloaded)} / {fmtBytes(total)}</span>
            )}
            {speedText && <span>{speedText}</span>}
            {job?.etaSeconds != null && ui === UiState.DOWNLOADING && (
              <span>ETA {fmtEta(job.etaSeconds)}</span>
            )}
          </p>
          <button className="secondary" onClick={cancel}>Cancel</button>
        </>
      )}

      {ui === UiState.COMPLETED && job && (
        <div className="done">
          <p className="ok">Download complete! Ready to play or save.</p>

          {showPlayer && (
            <MediaPlayer
              src={api.fileUrl(job.jobId, true)}
              title={job.outputFilename || media.title}
              isAudio={targetContainer === 'mp3' || format.type === 'AUDIO'}
            />
          )}

          <div className="done-actions">
            <a
              className="primary"
              href={api.fileUrl(job.jobId)}
              download={job.outputFilename || `media.${targetContainer}`}
            >
              Download ({job.outputFilename || `media.${targetContainer}`})
            </a>
            <button className="secondary" onClick={() => setShowPlayer((v) => !v)}>
              {showPlayer ? 'Hide Player' : 'Play in Browser'}
            </button>
            <button className="secondary" onClick={() => onFinished?.(job.jobId)}>
              Download Another Video
            </button>
          </div>
        </div>
      )}

      {(ui === UiState.ERROR || error) && (
        <div className="error-box" role="alert">
          <p>{error || 'Something went wrong.'}</p>
          <button className="secondary" onClick={() => onFinished?.()}>Back</button>
        </div>
      )}

      {ui === UiState.CANCELLED && (
        <div className="cancelled">
          <p>Download cancelled.</p>
          <button className="secondary" onClick={() => onFinished?.()}>Back</button>
        </div>
      )}
    </div>
  );
}
