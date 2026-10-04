package com.quickfetch.service;

import com.quickfetch.model.dto.FeedbackRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Records feedback (Section 35). Fire-and-forget: never blocks or fails a download.
 * MVP logs it; a DB sink can be added later behind this seam.
 */
@Service
public class FeedbackService {

    private static final Logger log = LoggerFactory.getLogger(FeedbackService.class);

    public void submit(FeedbackRequest req) {
        // Basic sanity only - feedback is best-effort and must not throw into the request path.
        if (req == null) return;
        String job = req.getJobId() == null ? "-" : req.getJobId();
        Integer rating = req.getRating();
        String category = req.getCategory() == null ? "GENERAL" : req.getCategory();
        String message = req.getMessage();
        if (message != null && message.length() > 1000) message = message.substring(0, 1000);
        log.info("FEEDBACK job={} rating={} category={} message={}", job, rating, category, message);
    }
}
