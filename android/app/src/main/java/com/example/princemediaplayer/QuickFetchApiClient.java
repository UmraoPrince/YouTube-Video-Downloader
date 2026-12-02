package com.example.princemediaplayer;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Lightweight HTTP client for the QuickFetch Spring Boot backend API (/api/v1/*).
 */
public class QuickFetchApiClient {

    public static class ApiException extends Exception {
        public final String code;

        public ApiException(String code, String message) {
            super(message);
            this.code = code;
        }
    }

    public static class FormatOption {
        public final String formatId;
        public final String type;
        public final String extension;
        public final Integer height;
        public final String quality;
        public final Long estimatedSize;
        public final boolean premium;

        public FormatOption(String formatId, String type, String extension,
                            Integer height, String quality, Long estimatedSize, boolean premium) {
            this.formatId = formatId;
            this.type = type;
            this.extension = extension;
            this.height = height;
            this.quality = quality;
            this.estimatedSize = estimatedSize;
            this.premium = premium;
        }

        public String displayLabel() {
            String q = quality != null ? quality : (height != null ? height + "p" : "auto");
            String ext = extension != null ? extension.toUpperCase() : "";
            String size = "";
            if (estimatedSize != null && estimatedSize > 0) {
                double mb = estimatedSize / (1024.0 * 1024.0);
                size = mb >= 1024
                        ? String.format(" · %.1f GB", mb / 1024.0)
                        : String.format(" · %.0f MB", mb);
            }
            String lock = premium ? " [Premium]" : "";
            return q + (ext.isEmpty() ? "" : " (" + ext + ")") + size + lock;
        }
    }

    public static class MediaAnalysis {
        public final String mediaId;
        public final String platform;
        public final String title;
        public final List<FormatOption> formats;

        public MediaAnalysis(String mediaId, String platform, String title, List<FormatOption> formats) {
            this.mediaId = mediaId;
            this.platform = platform;
            this.title = title;
            this.formats = formats;
        }
    }

    public static class JobStatusInfo {
        public final String jobId;
        public final String status;
        public final int progress;
        public final String speed;
        public final Long downloaded;
        public final Long total;
        public final Long etaSeconds;
        public final String stage;
        public final String outputFilename;
        public final String errorMessage;

        public JobStatusInfo(String jobId, String status, int progress, String speed,
                             Long downloaded, Long total, Long etaSeconds,
                             String stage, String outputFilename, String errorMessage) {
            this.jobId = jobId;
            this.status = status;
            this.progress = progress;
            this.speed = speed;
            this.downloaded = downloaded;
            this.total = total;
            this.etaSeconds = etaSeconds;
            this.stage = stage;
            this.outputFilename = outputFilename;
            this.errorMessage = errorMessage;
        }
    }

    public static MediaAnalysis analyze(String baseUrl, String mediaUrl) throws Exception {
        JSONObject body = new JSONObject();
        body.put("url", mediaUrl);
        JSONObject data = requestJson(normalizeBase(baseUrl) + "/api/v1/media/analyze", "POST", body, 65000);

        String mediaId = data.optString("mediaId", "");
        String platform = data.optString("platform", "");
        String title = data.optString("title", "Untitled media");
        JSONArray arr = data.optJSONArray("formats");
        List<FormatOption> formats = new ArrayList<>();
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                JSONObject f = arr.getJSONObject(i);
                Integer height = f.has("height") && !f.isNull("height") ? f.getInt("height") : null;
                Long size = f.has("estimatedSize") && !f.isNull("estimatedSize") ? f.getLong("estimatedSize") : null;
                formats.add(new FormatOption(
                        f.optString("formatId", ""),
                        f.optString("type", "VIDEO"),
                        f.optString("extension", "mp4"),
                        height,
                        f.optString("quality", null),
                        size,
                        f.optBoolean("premium", false)
                ));
            }
        }
        return new MediaAnalysis(mediaId, platform, title, formats);
    }

    public static String createDownload(String baseUrl, String mediaId, FormatOption format) throws Exception {
        JSONObject body = new JSONObject();
        body.put("mediaId", mediaId);
        body.put("formatId", format.formatId);
        if (format.height != null) {
            body.put("quality", format.height);
        }
        body.put("container", "AUDIO".equalsIgnoreCase(format.type) ? "mp3" : "mp4");
        JSONObject data = requestJson(normalizeBase(baseUrl) + "/api/v1/downloads", "POST", body, 15000);
        return data.getString("jobId");
    }

    public static JobStatusInfo getStatus(String baseUrl, String jobId) throws Exception {
        JSONObject data = requestJson(normalizeBase(baseUrl) + "/api/v1/downloads/" + jobId, "GET", null, 15000);
        int pct = data.has("progressPercent") ? data.optInt("progressPercent", -1) : data.optInt("progress", -1);
        Long dl = data.has("downloadedBytes") && !data.isNull("downloadedBytes")
                ? data.getLong("downloadedBytes")
                : (data.has("downloaded") && !data.isNull("downloaded") ? data.getLong("downloaded") : null);
        Long tot = data.has("totalBytes") && !data.isNull("totalBytes")
                ? data.getLong("totalBytes")
                : (data.has("total") && !data.isNull("total") ? data.getLong("total") : null);
        Long eta = data.has("etaSeconds") && !data.isNull("etaSeconds") ? data.getLong("etaSeconds") : null;
        String speed = data.has("speed") && !data.isNull("speed") ? data.optString("speed") : null;

        return new JobStatusInfo(
                data.optString("jobId", jobId),
                data.optString("status", "QUEUED"),
                pct,
                speed,
                dl,
                tot,
                eta,
                data.optString("stage", ""),
                data.has("outputFilename") && !data.isNull("outputFilename") ? data.optString("outputFilename") : null,
                data.has("errorMessage") && !data.isNull("errorMessage") ? data.optString("errorMessage") : null
        );
    }

    public static void cancelDownload(String baseUrl, String jobId) throws Exception {
        requestJson(normalizeBase(baseUrl) + "/api/v1/downloads/" + jobId + "/cancel", "POST", new JSONObject(), 10000);
    }

    public static String fileUrl(String baseUrl, String jobId) {
        return normalizeBase(baseUrl) + "/api/v1/downloads/" + jobId + "/file";
    }

    private static String normalizeBase(String baseUrl) {
        String trimmed = baseUrl == null ? "" : baseUrl.trim();
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed;
    }

    private static JSONObject requestJson(String endpoint, String method, JSONObject payload, int timeoutMs) throws Exception {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(endpoint);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod(method);
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(timeoutMs);
            conn.setRequestProperty("Accept", "application/json");
            if (payload != null) {
                conn.setDoOutput(true);
                conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
                byte[] bytes = payload.toString().getBytes(StandardCharsets.UTF_8);
                try (OutputStream os = conn.getOutputStream()) {
                    os.write(bytes);
                }
            }

            int code = conn.getResponseCode();
            InputStream stream = code >= 200 && code < 400 ? conn.getInputStream() : conn.getErrorStream();
            String raw = readAll(stream);
            if (raw.isEmpty()) {
                throw new IOException("Empty response from server (HTTP " + code + ")");
            }

            JSONObject root = new JSONObject(raw);
            if (!root.optBoolean("success", false)) {
                JSONObject err = root.optJSONObject("error");
                String errCode = err != null ? err.optString("code", "INTERNAL_ERROR") : "INTERNAL_ERROR";
                String errMsg = err != null ? err.optString("message", "Request failed") : "Request failed";
                throw new ApiException(errCode, errMsg);
            }
            return root.optJSONObject("data") != null ? root.getJSONObject("data") : new JSONObject();
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    private static String readAll(InputStream stream) throws IOException {
        if (stream == null) return "";
        StringBuilder sb = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line);
            }
        }
        return sb.toString();
    }
}
