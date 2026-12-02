package com.example.princemediaplayer;

import android.app.Activity;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;

import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.PlayerView;

public class PlayerActivity extends Activity {

    private static final String STATE_POSITION = "state_position";
    private static final String STATE_PLAY_WHEN_READY = "state_play_when_ready";

    private ExoPlayer player;
    private PlayerView playerView;
    private String videoUrl;
    private long playbackPosition = 0L;
    private boolean playWhenReady = true;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_player);

        playerView = findViewById(R.id.playerView);
        videoUrl = getIntent().getStringExtra("VIDEO_URL");

        if (savedInstanceState != null) {
            playbackPosition = savedInstanceState.getLong(STATE_POSITION, 0L);
            playWhenReady = savedInstanceState.getBoolean(STATE_PLAY_WHEN_READY, true);
        }

        if (videoUrl == null || videoUrl.isEmpty()) {
            Toast.makeText(this, "Video URL missing", Toast.LENGTH_SHORT).show();
            finish();
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (videoUrl != null && !videoUrl.isEmpty()) {
            initializePlayer();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (player == null && videoUrl != null && !videoUrl.isEmpty()) {
            initializePlayer();
        }
    }

    private void initializePlayer() {
        if (player != null) {
            return;
        }
        player = new ExoPlayer.Builder(this).build();
        playerView.setPlayer(player);

        MediaItem mediaItem = MediaItem.fromUri(Uri.parse(videoUrl));
        player.setMediaItem(mediaItem);
        player.setPlayWhenReady(playWhenReady);
        if (playbackPosition > 0) {
            player.seekTo(playbackPosition);
        }

        player.addListener(new Player.Listener() {
            @Override
            public void onPlayerError(PlaybackException error) {
                Toast.makeText(
                        PlayerActivity.this,
                        "Unable to play video (" + error.getErrorCodeName() + ")",
                        Toast.LENGTH_LONG
                ).show();
            }
        });

        player.prepare();
    }

    private void releasePlayer() {
        if (player != null) {
            playbackPosition = player.getCurrentPosition();
            playWhenReady = player.getPlayWhenReady();
            playerView.setPlayer(null);
            player.release();
            player = null;
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (player != null) {
            playbackPosition = player.getCurrentPosition();
            playWhenReady = player.getPlayWhenReady();
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        releasePlayer();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (player != null) {
            playbackPosition = player.getCurrentPosition();
            playWhenReady = player.getPlayWhenReady();
        }
        outState.putLong(STATE_POSITION, playbackPosition);
        outState.putBoolean(STATE_PLAY_WHEN_READY, playWhenReady);
    }
}
