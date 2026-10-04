package com.quickfetch.controller;

import com.quickfetch.model.ApiResponse;
import com.quickfetch.model.dto.FeedbackRequest;
import com.quickfetch.service.FeedbackService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Thin controller for feedback (Section 35). */
@RestController
@RequestMapping("/api/v1/feedback")
public class FeedbackController {

    private final FeedbackService feedbackService;

    public FeedbackController(FeedbackService feedbackService) {
        this.feedbackService = feedbackService;
    }

    @PostMapping
    public ApiResponse<Void> submit(@RequestBody FeedbackRequest req) {
        feedbackService.submit(req); // never throws into the request path
        return ApiResponse.ok(null);
    }
}
