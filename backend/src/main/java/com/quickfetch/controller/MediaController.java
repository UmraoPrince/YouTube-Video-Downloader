package com.quickfetch.controller;

import com.quickfetch.model.ApiResponse;
import com.quickfetch.model.MediaInfo;
import com.quickfetch.model.dto.AnalyzeRequest;
import com.quickfetch.service.MediaService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Thin controller (Section 58). All logic lives in MediaService. */
@RestController
@RequestMapping("/api/v1/media")
public class MediaController {

    private final MediaService mediaService;

    public MediaController(MediaService mediaService) {
        this.mediaService = mediaService;
    }

    @PostMapping("/analyze")
    public ApiResponse<MediaInfo> analyze(@RequestBody AnalyzeRequest req,
                                          @RequestHeader(value = "X-Forwarded-For", required = false) String xff,
                                          HttpServletRequest request) {
        String clientKey = ClientKeys.resolve(xff, request.getRemoteAddr());
        return ApiResponse.ok(mediaService.analyze(req.getUrl(), clientKey));
    }
}
