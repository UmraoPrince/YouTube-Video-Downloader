package com.quickfetch.controller;

import com.quickfetch.exception.AppException;
import com.quickfetch.model.ApiResponse;
import com.quickfetch.model.AppErrorCode;
import com.quickfetch.model.DownloadJob;
import com.quickfetch.model.JobStatus;
import com.quickfetch.model.dto.CreateDownloadRequest;
import com.quickfetch.model.dto.CreateDownloadResponse;
import com.quickfetch.model.dto.DownloadStatusResponse;
import com.quickfetch.repository.JobRepository;
import com.quickfetch.service.CleanupService;
import com.quickfetch.service.DownloadService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;

/** Thin controller for the download lifecycle (Section 58). */
@RestController
@RequestMapping("/api/v1/downloads")
public class DownloadController {

    private final DownloadService downloadService;
    private final JobRepository jobRepo;
    private final CleanupService cleanupService;

    public DownloadController(DownloadService downloadService, JobRepository jobRepo, CleanupService cleanupService) {
        this.downloadService = downloadService;
        this.jobRepo = jobRepo;
        this.cleanupService = cleanupService;
    }

    @PostMapping
    public ApiResponse<CreateDownloadResponse> create(@RequestBody CreateDownloadRequest req,
                                                      @RequestHeader(value = "X-Forwarded-For", required = false) String xff,
                                                      HttpServletRequest request) {
        String clientKey = ClientKeys.resolve(xff, request.getRemoteAddr());
        DownloadJob job = downloadService.create(req.getMediaId(), req.getFormatId(),
                req.getQuality(), req.getContainer(), clientKey);
        return ApiResponse.ok(new CreateDownloadResponse(job.getJobId(), job.getStatus().name()));
    }

    @GetMapping("/{jobId}")
    public ApiResponse<DownloadStatusResponse> status(@PathVariable String jobId) {
        DownloadJob job = requireJob(jobId);
        return ApiResponse.ok(DownloadStatusResponse.from(job));
    }

    @PostMapping("/{jobId}/cancel")
    public ApiResponse<Void> cancel(@PathVariable String jobId) {
        DownloadJob job = requireJob(jobId);
        JobStatus s = job.getStatus();
        if (s == JobStatus.COMPLETED || s == JobStatus.FAILED || s == JobStatus.CANCELLED || s == JobStatus.EXPIRED) {
            throw new AppException(AppErrorCode.CANCELLED, "This download can no longer be cancelled.");
        }
        // Transition to CANCELLED; the worker loop observes this and destroys the process.
        job.transitionTo(JobStatus.CANCELLED);
        job.setStage("cancelled");
        cleanupService.deleteJobDir(jobId);
        return ApiResponse.ok(null);
    }

    /** Streams the validated output file without loading it fully into RAM (Section 43/44). */
    @GetMapping("/{jobId}/file")
    public ResponseEntity<Resource> file(@PathVariable String jobId,
                                         @RequestParam(value = "inline", defaultValue = "false") boolean inline) {
        DownloadJob job = requireJob(jobId);
        if (job.getStatus() == JobStatus.EXPIRED) {
            throw new AppException(AppErrorCode.JOB_EXPIRED, "This file has expired and been removed.");
        }
        if (job.getStatus() != JobStatus.COMPLETED || job.getOutputFile() == null) {
            throw new AppException(AppErrorCode.JOB_NOT_FOUND, "The file isn't ready yet.");
        }
        java.io.File f = new java.io.File(job.getOutputFile());
        if (!f.exists()) {
            throw new AppException(AppErrorCode.JOB_EXPIRED, "This file has expired and been removed.");
        }
        Resource resource = new FileSystemResource(f);
        String filename = job.getOutputFilename() == null ? "media" : job.getOutputFilename();
        MediaType mt = contentTypeFor(filename);
        ContentDisposition disposition = (inline ? ContentDisposition.inline() : ContentDisposition.attachment())
                .filename(filename, StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .contentType(mt)
                .contentLength(f.length())
                .body(resource);
    }

    private DownloadJob requireJob(String jobId) {
        return jobRepo.findById(jobId)
                .orElseThrow(() -> new AppException(AppErrorCode.JOB_NOT_FOUND, "Job not found."));
    }

    private MediaType contentTypeFor(String filename) {
        String lc = filename.toLowerCase();
        if (lc.endsWith(".mp4")) return MediaType.parseMediaType("video/mp4");
        if (lc.endsWith(".webm")) return MediaType.parseMediaType("video/webm");
        if (lc.endsWith(".mkv")) return MediaType.parseMediaType("video/x-matroska");
        if (lc.endsWith(".mp3")) return MediaType.parseMediaType("audio/mpeg");
        if (lc.endsWith(".m4a")) return MediaType.parseMediaType("audio/mp4");
        return MediaType.APPLICATION_OCTET_STREAM;
    }
}
