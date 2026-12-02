// Thin API client for the QuickFetch backend. Every response is the unified envelope:
// { success: true, data } or { success: false, error: { code, message } }.

const BASE = import.meta.env.VITE_API_BASE || '';

async function request(path, options = {}) {
  const res = await fetch(BASE + path, {
    headers: { 'Content-Type': 'application/json' },
    ...options,
  });
  let body;
  try { body = await res.json(); } catch { body = null; }
  if (!body) throw new ApiError('INTERNAL_ERROR', 'Bad response from server.');
  if (!body.success) throw new ApiError(body.error.code, body.error.message);
  return body.data;
}

export class ApiError extends Error {
  constructor(code, message) {
    super(message);
    this.code = code;
  }
}

export const api = {
  analyze: (url) =>
    request('/api/v1/media/analyze', { method: 'POST', body: JSON.stringify({ url }) }),

  createDownload: ({ mediaId, formatId, quality, container }) =>
    request('/api/v1/downloads', {
      method: 'POST',
      body: JSON.stringify({ mediaId, formatId, quality, container }),
    }),

  getStatus: (jobId) => request(`/api/v1/downloads/${jobId}`),

  cancel: (jobId) =>
    request(`/api/v1/downloads/${jobId}/cancel`, { method: 'POST' }),

  fileUrl: (jobId, inline = false) =>
    `${BASE}/api/v1/downloads/${jobId}/file${inline ? '?inline=1' : ''}`,

  feedback: ({ jobId, rating, comment }) =>
    request('/api/v1/feedback', {
      method: 'POST',
      body: JSON.stringify({ jobId, rating, comment }),
    }),
};
