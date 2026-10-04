// Explicit UI state machine (Section 31). No implicit "busy" booleans.
export const UiState = {
  IDLE: 'IDLE',
  ANALYZING: 'ANALYZING',
  READY: 'READY',
  STARTING_DOWNLOAD: 'STARTING_DOWNLOAD',
  DOWNLOADING: 'DOWNLOADING',
  PROCESSING: 'PROCESSING',
  COMPLETED: 'COMPLETED',
  ERROR: 'ERROR',
  CANCELLED: 'CANCELLED',
};

const ALLOWED = {
  [UiState.IDLE]: new Set([UiState.ANALYZING, UiState.ERROR]),
  [UiState.ANALYZING]: new Set([UiState.READY, UiState.ERROR, UiState.IDLE]),
  [UiState.READY]: new Set([UiState.STARTING_DOWNLOAD, UiState.ERROR, UiState.IDLE]),
  [UiState.STARTING_DOWNLOAD]: new Set([UiState.DOWNLOADING, UiState.PROCESSING, UiState.ERROR, UiState.READY]),
  [UiState.DOWNLOADING]: new Set([UiState.PROCESSING, UiState.COMPLETED, UiState.ERROR, UiState.CANCELLED]),
  [UiState.PROCESSING]: new Set([UiState.COMPLETED, UiState.ERROR, UiState.CANCELLED]),
  [UiState.COMPLETED]: new Set([UiState.IDLE, UiState.READY]),
  [UiState.ERROR]: new Set([UiState.IDLE, UiState.ANALYZING, UiState.READY]),
  [UiState.CANCELLED]: new Set([UiState.IDLE, UiState.READY]),
};

export function canTransition(from, to) {
  return (ALLOWED[from] || new Set()).has(to);
}

// Map a backend job status/stage onto the UI state.
export function uiStateFromJob(state, job) {
  switch (job.status) {
    case 'QUEUED': return UiState.DOWNLOADING;
    case 'DOWNLOADING': return job.progressPercent >= 0 ? UiState.DOWNLOADING : UiState.DOWNLOADING;
    case 'PROCESSING': return UiState.PROCESSING;
    case 'COMPLETED': return UiState.COMPLETED;
    case 'FAILED': return UiState.ERROR;
    case 'CANCELLED': return UiState.CANCELLED;
    default: return state;
  }
}
