// Feedback (mirrors FeedbackService.java): fire-and-forget, never blocks the caller.
import { jobStore } from '../repository/store.js';

export function submitFeedback({ jobId, rating, comment }) {
  const job = jobId ? jobStore.get(jobId) : null;
  console.log(`[feedback] job=${jobId || 'n/a'} rating=${rating ?? 'n/a'} comment=${comment || ''}`);
  if (job) console.log(`[feedback]   -> status=${job.status} stage=${job.stage} media=${job.mediaId}`);
  return { received: true };
}
