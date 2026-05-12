package com.mediaeditor.app.ui.activities;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.exoplayer2.ExoPlayer;
import com.google.android.exoplayer2.MediaItem;
import com.google.android.exoplayer2.Player;
import com.mediaeditor.app.R;
import com.mediaeditor.app.services.FFmpegService;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class EditorActivity extends AppCompatActivity {
    private static final String EXTRA_MEDIA_PATH = "media_path";
    private static final String EXTRA_IS_VIDEO = "is_video";
    
    private ExoPlayer player;
    private VideoView videoView;
    private ImageView imagePreview;
    private SeekBar seekBar;
    private TextView tvCurrentTime, tvTotalTime;
    private EditText etStartTime, etEndTime;
    private Button btnTrim, btnExport;
    private CheckBox cbMute;
    
    private String mediaPath;
    private boolean isVideo;
    private long mediaDuration;
    private FFmpegService ffmpegService;
    private ExecutorService executor;
    private Handler mainHandler;

    public static Intent createIntent(String mediaPath, boolean isVideo) {
        Intent intent = new Intent();
        intent.putExtra(EXTRA_MEDIA_PATH, mediaPath);
        intent.putExtra(EXTRA_IS_VIDEO, isVideo);
        return intent;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_editor);
        
        initializeViews();
        initializePlayer();
        loadMedia();
    }

    private void initializeViews() {
        videoView = findViewById(R.id.video_view);
        imagePreview = findViewById(R.id.image_preview);
        seekBar = findViewById(R.id.seek_bar);
        tvCurrentTime = findViewById(R.id.tv_current_time);
        tvTotalTime = findViewById(R.id.tv_total_time);
        etStartTime = findViewById(R.id.et_start_time);
        etEndTime = findViewById(R.id.et_end_time);
        btnTrim = findViewById(R.id.btn_trim);
        btnExport = findViewById(R.id.btn_export);
        cbMute = findViewById(R.id.cb_mute);
        
        btnTrim.setOnClickListener(v -> trimMedia());
        btnExport.setOnClickListener(v -> exportMedia());
        
        mainHandler = new Handler(Looper.getMainLooper());
        executor = Executors.newSingleThreadExecutor();
        ffmpegService = new FFmpegService(this);
    }

    private void initializePlayer() {
        player = new ExoPlayer.Builder(this).build();
        videoView.setPlayer(player);
        
        player.addListener(new Player.Listener() {
            @Override
            public void onPlaybackStateChanged(int state) {
                if (state == Player.STATE_READY) {
                    mediaDuration = player.getDuration();
                    updateTimeDisplay();
                }
            }
        });
    }

    private void loadMedia() {
        mediaPath = getIntent().getStringExtra(EXTRA_MEDIA_PATH);
        isVideo = getIntent().getBooleanExtra(EXTRA_IS_VIDEO, true);
        
        if (mediaPath == null) {
            Toast.makeText(this, R.string.no_media_selected, Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        
        if (isVideo) {
            videoView.setVisibility(View.VISIBLE);
            imagePreview.setVisibility(View.GONE);
            MediaItem mediaItem = MediaItem.fromUri(Uri.fromFile(new File(mediaPath)));
            player.setMediaItem(mediaItem);
            player.prepare();
            setupSeekBar();
        } else {
            videoView.setVisibility(View.GONE);
            imagePreview.setVisibility(View.VISIBLE);
            loadAudioVisualization();
        }
    }

    private void loadAudioVisualization() {
        try {
            MediaMetadataRetriever retriever = new MediaMetadataRetriever();
            retriever.setDataSource(mediaPath);
            
            String durationStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            mediaDuration = durationStr != null ? Long.parseLong(durationStr) : 0;
            
            Bitmap defaultArt = Bitmap.createBitmap(800, 400, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(defaultArt);
            Paint paint = new Paint();
            paint.setColor(0xFF2196F3);
            canvas.drawRect(new RectF(0, 0, 800, 400), paint);
            imagePreview.setImageBitmap(defaultArt);
            
            retriever.release();
            updateTimeDisplay();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void setupSeekBar() {
        seekBar.setMax((int) mediaDuration);
        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) {
                    player.seekTo(progress);
                    updateCurrentTimeDisplay(progress);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                if (player != null && player.isPlaying()) {
                    seekBar.setProgress((int) player.getCurrentPosition());
                    updateCurrentTimeDisplay(player.getCurrentPosition());
                }
                mainHandler.postDelayed(this, 100);
            }
        });
    }

    private void updateTimeDisplay() {
        tvTotalTime.setText(formatTime(mediaDuration));
        etEndTime.setText(formatTime(mediaDuration));
        etStartTime.setText("00:00:00");
    }

    private void updateCurrentTimeDisplay(long timeMs) {
        tvCurrentTime.setText(formatTime(timeMs));
    }

    private String formatTime(long timeMs) {
        long seconds = (timeMs / 1000) % 60;
        long minutes = (timeMs / (1000 * 60)) % 60;
        long hours = (timeMs / (1000 * 60 * 60));
        
        return String.format("%02d:%02d:%02d", hours, minutes, seconds);
    }

    private long parseTimeToMs(String timeStr) {
        try {
            String[] parts = timeStr.split(":");
            long hours = Long.parseLong(parts[0]);
            long minutes = Long.parseLong(parts[1]);
            long seconds = Long.parseLong(parts[2]);
            return (hours * 3600 + minutes * 60 + seconds) * 1000;
        } catch (Exception e) {
            return 0;
        }
    }

    private void trimMedia() {
        String startTime = etStartTime.getText().toString();
        String endTime = etEndTime.getText().toString();
        
        long startMs = parseTimeToMs(startTime);
        long endMs = parseTimeToMs(endTime);
        
        if (endMs <= startMs) {
            Toast.makeText(this, "End time must be after start time", Toast.LENGTH_SHORT).show();
            return;
        }
        
        executor.execute(() -> {
            String outputPath = getOutputPath();
            boolean success = ffmpegService.trimMedia(mediaPath, outputPath, startMs, endMs, !cbMute.isChecked());
            
            mainHandler.post(() -> {
                if (success) {
                    Toast.makeText(this, "Trimmed: " + outputPath, Toast.LENGTH_LONG).show();
                    mediaPath = outputPath;
                    loadMedia();
                } else {
                    Toast.makeText(this, R.string.error, Toast.LENGTH_SHORT).show();
                }
            });
        });
    }

    private void exportMedia() {
        executor.execute(() -> {
            String outputPath = getOutputPath();
            boolean success;
            
            if (isVideo) {
                success = ffmpegService.extractAudio(mediaPath, outputPath);
            } else {
                success = ffmpegService.convertAudioFormat(mediaPath, outputPath, "wav");
            }
            
            mainHandler.post(() -> {
                if (success) {
                    Toast.makeText(this, "Exported: " + outputPath, Toast.LENGTH_LONG).show();
                } else {
                    Toast.makeText(this, R.string.error, Toast.LENGTH_SHORT).show();
                }
            });
        });
    }

    private String getOutputPath() {
        File outputDir = getExternalFilesDir(android.os.Environment.DIRECTORY_MOVIES);
        File mediaDir = new File(outputDir, "MediaEditor");
        if (!mediaDir.exists()) {
            mediaDir.mkdirs();
        }
        String extension = isVideo ? "mp4" : "wav";
        String timestamp = String.valueOf(System.currentTimeMillis());
        return new File(mediaDir, "export_" + timestamp + "." + extension).getAbsolutePath();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (player != null) {
            player.release();
            player = null;
        }
        executor.shutdown();
    }
}
