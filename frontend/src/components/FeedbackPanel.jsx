import { useState } from 'react';
import { api } from '../services/api.js';

// Non-blocking, optional feedback after a successful download (Section 36).
export default function FeedbackPanel({ jobId, onDismiss }) {
  const [sent, setSent] = useState(false);
  const [rating, setRating] = useState(null);
  const [comment, setComment] = useState('');

  const submit = async () => {
    if (!rating) return;
    try { await api.feedback({ jobId, rating, comment: comment.trim() || null }); } catch {}
    setSent(true);
  };

  if (sent) return <p className="thanks">Thanks for the feedback!</p>;

  return (
    <div className="feedback">
      <p>How did it go?</p>
      <div className="stars" role="radiogroup" aria-label="Rating">
        {[1, 2, 3, 4, 5].map((n) => (
          <button key={n} role="radio" aria-checked={rating === n}
                  className={rating >= n ? 'on' : ''}
                  onClick={() => setRating(n)}>★</button>
        ))}
      </div>
      <textarea
        placeholder="Anything else? (optional)"
        value={comment}
        onChange={(e) => setComment(e.target.value)}
        rows={2}
      />
      <div className="row">
        <button className="primary" disabled={!rating} onClick={submit}>Send</button>
        <button className="ghost" onClick={onDismiss}>Skip</button>
      </div>
    </div>
  );
}
