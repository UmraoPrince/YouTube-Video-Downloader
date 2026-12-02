package com.example.princemediaplayer;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {

    private static final String PREFS_NAME = "prince_media_prefs";
    private static final String KEY_BACKEND_URL = "backend_url";
    private static final String DEFAULT_BACKEND_URL = "http://10.0.2.2:8080";
    private static final int REQ_LOCAL_VIDEO = 100;
    private static final int REQ_STORAGE_PERMISSION = 101;

    private EditText videoUrl;
    private EditText backendUrl;
    private Button analyzeButton;
    private Button playButton;
    private Button downloadButton;
    private Button localButton;
    private Button cancelJobButton;
    private LinearLayout progressContainer;
    private TextView statusText;
    private ProgressBar downloadProgress;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private String activeJobId;
    private Runnable pollRunnable;
    private String pendingDownloadUrl;
    private String pendingDownloadFilename;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        videoUrl = findViewById(R.id.videoUrl);
        backendUrl = findViewById(R.id.backendUrl);
        analyzeButton = findViewById(R.id.analyzeButton);
        playButton = findViewById(R.id.playUrlButton);
        downloadButton = findViewById(R.id.downloadButton);
        localButton = findViewById(R.id.localButton);
        cancelJobButton = findViewById(R.id.cancelJobButton);
        progressContainer = findViewById(R.id.progressContainer);
        statusText = findViewById(R.id.statusText);
        downloadProgress = findViewById(R.id.downloadProgress);

        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        backendUrl.setText(prefs.getString(KEY_BACKEND_URL, DEFAULT_BACKEND_URL));

        analyzeButton.setOnClickListener(v -> {
            String url = videoUrl.getText().toString().trim();
            if (isValidUrl(url)) {
                analyzeAndChoose(url, false);
            } else {
                showMessage("Valid HTTP/HTTPS video URL enter karo");
            }
        });

        playButton.setOnClickListener(v -> {
            String url = videoUrl.getText().toString().trim();
            if (!isValidUrl(url)) {
                showMessage("Valid HTTP/HTTPS video URL enter karo");
                return;
            }
            if (isPlatformPageUrl(url)) {
                analyzeAndChoose(url, true);
            } else {
                openPlayer(url);
            }
        });

        downloadButton.setOnClickListener(v -> {
            String url = videoUrl.getText().toString().trim();
            if (!isValidUrl(url)) {
                showMessage("Valid direct video URL enter karo");
                return;
            }
            if (isPlatformPageUrl(url)) {
                analyzeAndChoose(url, false);
            } else {
                downloadVideo(url, "PrinceMedia_" + System.currentTimeMillis() + ".mp4");
            }
        });

        localButton.setOnClickListener(v -> {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.setType("video/*");
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(intent, REQ_LOCAL_VIDEO);
        });

        cancelJobButton.setOnClickListener(v -> cancelActiveJob());
    }

    private String getSavedBackendUrl() {
        String apiBase = backendUrl.getText().toString().trim();
        if (apiBase.isEmpty()) {
            apiBase = DEFAULT_BACKEND_URL;
            backendUrl.setText(apiBase);
        }
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                .edit()
                .putString(KEY_BACKEND_URL, apiBase)
                .apply();
        return apiBase;
    }

    private boolean isValidUrl(String value) {
        try {
            Uri uri = Uri.parse(value);
            String scheme = uri.getScheme();
            return uri.getHost() != null &&
                    ("https".equalsIgnoreCase(scheme) || "http".equalsIgnoreCase(scheme));
        } catch (Exception e) {
            return false;
        }
    }

    private boolean isPlatformPageUrl(String value) {
        try {
            String host = Uri.parse(value).getHost();
            if (host == null) return false;
            host = host.toLowerCase(Locale.ROOT);
            if (host.startsWith("www.")) host = host.substring(4);
            return host.equals("youtube.com") || host.endsWith(".youtube.com")
                    || host.equals("youtu.be")
                    || host.equals("instagram.com") || host.endsWith(".instagram.com")
                    || host.equals("facebook.com") || host.endsWith(".facebook.com")
                    || host.equals("fb.watch") || host.equals("fb.com");
        } catch (Exception e) {
            return false;
        }
    }

    private void analyzeAndChoose(String mediaUrl, boolean playAfterComplete) {
        String apiBase = getSavedBackendUrl();
        if (!isValidUrl(apiBase)) {
            showMessage("Valid Backend API URL enter karo (e.g. http://10.0.2.2:8080)");
            return;
        }

        setBusyState(true, "Analyzing link (fetching up to 1080p)...", true);
        executor.execute(() -> {
            try {
                QuickFetchApiClient.MediaAnalysis analysis = QuickFetchApiClient.analyze(apiBase, mediaUrl);
                mainHandler.post(() -> {
                    setBusyState(false, null, false);
                    showFormatChooser(apiBase, analysis, playAfterComplete);
                });
            } catch (Exception e) {
                mainHandler.post(() -> {
                    setBusyState(false, null, false);
                    showMessage("Analyze error: " + e.getMessage());
                });
            }
        });
    }

    private void showFormatChooser(String apiBase, QuickFetchApiClient.MediaAnalysis analysis, boolean playAfterComplete) {
        List<QuickFetchApiClient.FormatOption> formats = analysis.formats;
        if (formats.isEmpty()) {
            showMessage("Koi downloadable format nahi mila.");
            return;
        }

        String[] labels = new String[formats.size()];
        for (int i = 0; i < formats.size(); i++) {
            labels[i] = formats.get(i).displayLabel();
        }

        new AlertDialog.Builder(this)
                .setTitle(analysis.title)
                .setItems(labels, (dialog, which) -> {
                    QuickFetchApiClient.FormatOption chosen = formats.get(which);
                    if (chosen.premium) {
                        showMessage("Yeh quality Premium ke liye locked hai.");
                        return;
                    }
                    startBackendDownload(apiBase, analysis.mediaId, chosen, playAfterComplete);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void startBackendDownload(String apiBase, String mediaId,
                                      QuickFetchApiClient.FormatOption chosen, boolean playAfterComplete) {
        setBusyState(true, "Starting " + (chosen.quality != null ? chosen.quality : "download") + "...", true);
        executor.execute(() -> {
            try {
                String jobId = QuickFetchApiClient.createDownload(apiBase, mediaId, chosen);
                mainHandler.post(() -> {
                    activeJobId = jobId;
                    cancelJobButton.setVisibility(View.VISIBLE);
                    pollJob(apiBase, jobId, playAfterComplete);
                });
            } catch (Exception e) {
                mainHandler.post(() -> {
                    setBusyState(false, null, false);
                    showMessage("Start error: " + e.getMessage());
                });
            }
        });
    }

    private void pollJob(String apiBase, String jobId, boolean playAfterComplete) {
        stopPolling();
        pollRunnable = new Runnable() {
            @Override
            public void run() {
                executor.execute(() -> {
                    try {
                        QuickFetchApiClient.JobStatusInfo info = QuickFetchApiClient.getStatus(apiBase, jobId);
                        mainHandler.post(() -> handleJobUpdate(apiBase, info, playAfterComplete));
                    } catch (Exception e) {
                        mainHandler.post(() -> {
                            stopPolling();
                            setBusyState(false, null, false);
                            showMessage("Status error: " + e.getMessage());
                        });
                    }
                });
            }
        };
        mainHandler.post(pollRunnable);
    }

    private void handleJobUpdate(String apiBase, QuickFetchApiClient.JobStatusInfo info, boolean playAfterComplete) {
        if (activeJobId == null || !activeJobId.equals(info.jobId)) {
            return;
        }

        switch (info.status) {
            case "QUEUED":
            case "DOWNLOADING":
            case "PROCESSING":
                StringBuilder msg = new StringBuilder("PROCESSING".equals(info.status) ? "Merging / converting..." : "Downloading...");
                if (info.progress >= 0) {
                    downloadProgress.setIndeterminate(false);
                    downloadProgress.setProgress(info.progress);
                    msg.append(" ").append(info.progress).append("%");
                } else {
                    downloadProgress.setIndeterminate(true);
                }
                if (info.speed != null) {
                    msg.append(" · ").append(info.speed);
                }
                statusText.setText(msg.toString());
                mainHandler.postDelayed(pollRunnable, 1000);
                break;

            case "COMPLETED":
                stopPolling();
                activeJobId = null;
                setBusyState(false, null, false);
                String fileUrl = QuickFetchApiClient.fileUrl(apiBase, info.jobId);
                String filename = info.outputFilename != null
                        ? info.outputFilename
                        : ("PrinceMedia_" + System.currentTimeMillis() + ".mp4");
                if (playAfterComplete) {
                    openPlayer(fileUrl);
                } else {
                    downloadVideo(fileUrl, filename);
                    new AlertDialog.Builder(this)
                            .setTitle("Download Ready")
                            .setMessage("Saved via Download Manager: " + filename)
                            .setPositiveButton("Play Now", (d, w) -> openPlayer(fileUrl))
                            .setNegativeButton("Close", null)
                            .show();
                }
                break;

            case "FAILED":
            case "CANCELLED":
                stopPolling();
                activeJobId = null;
                setBusyState(false, null, false);
                showMessage(info.errorMessage != null ? info.errorMessage : "Download " + info.status.toLowerCase(Locale.ROOT));
                break;

            default:
                mainHandler.postDelayed(pollRunnable, 1000);
                break;
        }
    }

    private void cancelActiveJob() {
        String jobId = activeJobId;
        if (jobId == null) return;
        String apiBase = getSavedBackendUrl();
        stopPolling();
        activeJobId = null;
        setBusyState(false, null, false);
        executor.execute(() -> {
            try {
                QuickFetchApiClient.cancelDownload(apiBase, jobId);
            } catch (Exception ignored) {
            }
        });
        showMessage("Download cancelled.");
    }

    private void stopPolling() {
        if (pollRunnable != null) {
            mainHandler.removeCallbacks(pollRunnable);
            pollRunnable = null;
        }
    }

    private void setBusyState(boolean busy, String text, boolean indeterminate) {
        analyzeButton.setEnabled(!busy);
        playButton.setEnabled(!busy);
        downloadButton.setEnabled(!busy);
        if (busy) {
            progressContainer.setVisibility(View.VISIBLE);
            statusText.setText(text != null ? text : "Working...");
            downloadProgress.setIndeterminate(indeterminate);
            if (indeterminate) downloadProgress.setProgress(0);
            cancelJobButton.setVisibility(activeJobId != null ? View.VISIBLE : View.GONE);
        } else {
            progressContainer.setVisibility(View.GONE);
            cancelJobButton.setVisibility(View.GONE);
        }
    }

    private void openPlayer(String url) {
        Intent intent = new Intent(this, PlayerActivity.class);
        intent.putExtra("VIDEO_URL", url);
        startActivity(intent);
    }

    private void downloadVideo(String url, String filename) {
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P
                && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            pendingDownloadUrl = url;
            pendingDownloadFilename = filename;
            requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, REQ_STORAGE_PERMISSION);
            return;
        }

        try {
            DownloadManager.Request request = new DownloadManager.Request(Uri.parse(url));
            request.setTitle(filename);
            request.setDescription("Downloading video via Prince Media...");
            request.setAllowedOverMetered(true);
            request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, sanitizeForAndroid(filename));

            DownloadManager manager = (DownloadManager) getSystemService(Context.DOWNLOAD_SERVICE);
            if (manager == null) {
                showMessage("DownloadManager unavailable");
                return;
            }
            manager.enqueue(request);
            showMessage("Download started: " + filename);
        } catch (Exception e) {
            showMessage("Download error: " + e.getMessage());
        }
    }

    private String sanitizeForAndroid(String name) {
        String safe = name == null ? "PrinceMedia.mp4" : name.replaceAll("[\\\\/:*?\"<>|]", "_").trim();
        return safe.isEmpty() ? "PrinceMedia.mp4" : safe;
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_STORAGE_PERMISSION) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED
                    && pendingDownloadUrl != null) {
                String u = pendingDownloadUrl;
                String f = pendingDownloadFilename;
                pendingDownloadUrl = null;
                pendingDownloadFilename = null;
                downloadVideo(u, f);
            } else {
                showMessage("Storage permission required to save to Downloads.");
            }
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_LOCAL_VIDEO && resultCode == RESULT_OK && data != null) {
            Uri selectedVideo = data.getData();
            if (selectedVideo != null) {
                openPlayer(selectedVideo.toString());
            }
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        stopPolling();
        executor.shutdownNow();
    }

    private void showMessage(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }
}
