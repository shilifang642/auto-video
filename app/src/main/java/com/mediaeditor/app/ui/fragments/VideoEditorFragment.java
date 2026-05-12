package com.mediaeditor.app.ui.fragments;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import com.google.android.exoplayer2.ExoPlayer;
import com.google.android.exoplayer2.MediaItem;
import com.google.android.exoplayer2.Player;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.slider.Slider;
import com.mediaeditor.app.R;
import com.mediaeditor.app.services.FFmpegService;
import com.mediaeditor.app.ui.activities.EditorActivity;
import com.mediaeditor.app.ui.activities.MainActivity;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class VideoEditorFragment extends Fragment implements MainActivity.MediaSelectionListener {
    private static final int PICK_VIDEO_REQUEST = 1001;
    
    private VideoView videoView;
    private ImageView ivThumbnail;
    private SeekBar seekBar;
    private TextView tvCurrentTime, tvTotalTime, tvVideoInfo;
    private Button btnSelectVideo, btnTrim, btnMerge, btnExtractAudio, btnSpeedChange;
    private Slider sliderSpeed;
    private Spinner spinnerEffect;
    private ExoPlayer player;
    private String currentVideoPath;
    private long videoDuration;
    private FFmpegService ffmpegService;
    private ExecutorService executor;
    private Handler mainHandler;
    private boolean isVideoLoaded = false;
    private List<String> selectedVideos = new ArrayList<>();

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                           @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_video_editor, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        
        initializeViews(view);
        initializeServices();
        setupListeners();
    }

    private void initializeViews(View view) {
        videoView = view.findViewById(R.id.video_view);
        ivThumbnail = view.findViewById(R.id.iv_thumbnail);
        seekBar = view.findViewById(R.id.seek_bar);
        tvCurrentTime = view.findViewById(R.id.tv_current_time);
        tvTotalTime = view.findViewById(R.id.tv_total_time);
        tvVideoInfo = view.findViewById(R.id.tv_video_info);
        btnSelectVideo = view.findViewById(R.id.btn_select_video);
        btnTrim = view.findViewById(R.id.btn_trim);
        btnMerge = view.findViewById(R.id.btn_merge);
        btnExtractAudio = view.findViewById(R.id.btn_extract_audio);
        btnSpeedChange = view.findViewById(R.id.btn_speed_change);
        sliderSpeed = view.findViewById(R.id.slider_speed);
        spinnerEffect = view.findViewById(R.id.spinner_effect);
        
        setupSpinner();
        setupSlider();
    }

    private void setupSpinner() {
        String[] effects = {"None", "Fade In", "Fade Out", "Reverse", "Echo"};
        ArrayAdapter<String> adapter = new ArrayAdapter<>(
            requireContext(),
            android.R.layout.simple_spinner_item,
            effects
        );
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerEffect.setAdapter(adapter);
    }

    private void setupSlider() {
        sliderSpeed.setValue(1.0f);
        sliderSpeed.setLabelFormatter(value -> String.format("%.1fx", value));
    }

    private void initializeServices() {
        ffmpegService = new FFmpegService(requireContext());
        executor = Executors.newSingleThreadExecutor();
        mainHandler = new Handler(Looper.getMainLooper());
    }

    private void setupListeners() {
        btnSelectVideo.setOnClickListener(v -> openVideoPicker());
        
        btnTrim.setOnClickListener(v -> {
            if (currentVideoPath != null) {
                openEditor(currentVideoPath);
            } else {
                Toast.makeText(requireContext(), R.string.no_media_selected, Toast.LENGTH_SHORT).show();
            }
        });
        
        btnMerge.setOnClickListener(v -> {
            if (selectedVideos.size() >= 2) {
                mergeVideos();
            } else {
                Toast.makeText(requireContext(), 
                    "Select at least 2 videos to merge", Toast.LENGTH_SHORT).show();
            }
        });
        
        btnExtractAudio.setOnClickListener(v -> {
            if (currentVideoPath != null) {
                extractAudio();
            } else {
                Toast.makeText(requireContext(), R.string.no_media_selected, Toast.LENGTH_SHORT).show();
            }
        });
        
        btnSpeedChange.setOnClickListener(v -> {
            if (currentVideoPath != null) {
                changeVideoSpeed();
            } else {
                Toast.makeText(requireContext(), R.string.no_media_selected, Toast.LENGTH_SHORT).show();
            }
        });
        
        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser && player != null) {
                    player.seekTo(progress);
                    updateCurrentTime(progress);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {}
        });
    }

    private void openVideoPicker() {
        Intent intent = new Intent(Intent.ACTION_PICK);
        intent.setType("video/*");
        startActivityForResult(Intent.createChooser(intent, getString(R.string.select_media)), 
            PICK_VIDEO_REQUEST);
    }

    @Override
    public void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        
        if (requestCode == PICK_VIDEO_REQUEST && resultCode == getActivity().RESULT_OK && data != null) {
            Uri videoUri = data.getData();
            if (videoUri != null) {
                String videoPath = getPathFromUri(videoUri);
                onMediaSelected(videoPath);
            }
        }
    }

    private String getPathFromUri(Uri uri) {
        String path = null;
        String[] projection = {android.provider.MediaStore.Video.Media.DATA};
        
        try {
            android.database.Cursor cursor = requireContext().getContentResolver()
                .query(uri, projection, null, null, null);
            if (cursor != null && cursor.moveToFirst()) {
                int columnIndex = cursor.getColumnIndexOrThrow(
                    android.provider.MediaStore.Video.Media.DATA
                );
                path = cursor.getString(columnIndex);
                cursor.close();
            }
        } catch (Exception e) {
            e.printStackTrace();
            path = uri.getPath();
        }
        
        return path;
    }

    @Override
    public void onMediaSelected(String path) {
        if (path != null && (path.endsWith(".mp4") || path.endsWith(".avi") || 
            path.endsWith(".mkv") || path.endsWith(".mov"))) {
            currentVideoPath = path;
            selectedVideos.add(path);
            loadVideo(path);
        }
    }

    private void loadVideo(String videoPath) {
        try {
            MediaMetadataRetriever retriever = new MediaMetadataRetriever();
            retriever.setDataSource(videoPath);
            
            String durationStr = retriever.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_DURATION
            );
            videoDuration = durationStr != null ? Long.parseLong(durationStr) : 0;
            
            Bitmap thumbnail = retriever.getFrameAtTime(0);
            if (thumbnail != null) {
                ivThumbnail.setImageBitmap(thumbnail);
                ivThumbnail.setVisibility(View.VISIBLE);
            }
            
            File videoFile = new File(videoPath);
            String fileSize = formatFileSize(videoFile.length());
            String info = String.format("Duration: %s | Size: %s", 
                formatTime(videoDuration), fileSize);
            tvVideoInfo.setText(info);
            tvVideoInfo.setVisibility(View.VISIBLE);
            
            retriever.release();
            
            seekBar.setMax((int) videoDuration);
            tvTotalTime.setText(formatTime(videoDuration));
            
            isVideoLoaded = true;
            startPlayback(videoPath);
            
        } catch (Exception e) {
            Log.e("VideoEditorFragment", "Error loading video", e);
            Toast.makeText(requireContext(), "Error loading video", Toast.LENGTH_SHORT).show();
        }
    }

    private void startPlayback(String videoPath) {
        if (player == null) {
            player = new ExoPlayer.Builder(requireContext()).build();
        }
        
        MediaItem mediaItem = MediaItem.fromUri(Uri.fromFile(new File(videoPath)));
        player.setMediaItem(mediaItem);
        player.prepare();
        player.play();
        
        updatePlaybackProgress();
    }

    private void updatePlaybackProgress() {
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                if (player != null && player.isPlaying()) {
                    int currentPosition = (int) player.getCurrentPosition();
                    seekBar.setProgress(currentPosition);
                    updateCurrentTime(currentPosition);
                }
                mainHandler.postDelayed(this, 100);
            }
        });
    }

    private void updateCurrentTime(long timeMs) {
        tvCurrentTime.setText(formatTime(timeMs));
    }

    private void openEditor(String videoPath) {
        Intent intent = EditorActivity.createIntent(videoPath, true);
        startActivity(intent);
    }

    private void mergeVideos() {
        if (selectedVideos.size() < 2) {
            Toast.makeText(requireContext(), "Select at least 2 videos", Toast.LENGTH_SHORT).show();
            return;
        }
        
        Toast.makeText(requireContext(), R.string.processing, Toast.LENGTH_SHORT).show();
        
        executor.execute(() -> {
            String outputPath = generateOutputPath("merged_video", "mp4");
            boolean success = ffmpegService.mergeVideos(selectedVideos, outputPath);
            
            mainHandler.post(() -> {
                if (success) {
                    Toast.makeText(requireContext(), 
                        "Videos merged: " + outputPath, Toast.LENGTH_LONG).show();
                    selectedVideos.clear();
                    loadVideo(outputPath);
                } else {
                    Toast.makeText(requireContext(), R.string.error, Toast.LENGTH_SHORT).show();
                }
            });
        });
    }

    private void extractAudio() {
        Toast.makeText(requireContext(), R.string.processing, Toast.LENGTH_SHORT).show();
        
        executor.execute(() -> {
            String outputPath = generateOutputPath("extracted_audio", "wav");
            boolean success = ffmpegService.extractAudio(currentVideoPath, outputPath);
            
            mainHandler.post(() -> {
                if (success) {
                    Toast.makeText(requireContext(), 
                        "Audio extracted: " + outputPath, Toast.LENGTH_LONG).show();
                } else {
                    Toast.makeText(requireContext(), R.string.error, Toast.LENGTH_SHORT).show();
                }
            });
        });
    }

    private void changeVideoSpeed() {
        if (currentVideoPath == null) return;
        
        float speed = sliderSpeed.getValue();
        String effect = spinnerEffect.getSelectedItem().toString().toLowerCase();
        
        Toast.makeText(requireContext(), R.string.processing, Toast.LENGTH_SHORT).show();
        
        executor.execute(() -> {
            String outputPath;
            boolean success;
            
            if (speed != 1.0f) {
                outputPath = generateOutputPath("speed_changed", "mp4");
                success = ffmpegService.speedUpVideo(currentVideoPath, outputPath, speed);
            } else {
                Toast.makeText(requireContext(), 
                    "Speed is already 1.0x", Toast.LENGTH_SHORT).show();
                return;
            }
            
            mainHandler.post(() -> {
                if (success) {
                    Toast.makeText(requireContext(), 
                        "Video speed changed: " + outputPath, Toast.LENGTH_LONG).show();
                    loadVideo(outputPath);
                } else {
                    Toast.makeText(requireContext(), R.string.error, Toast.LENGTH_SHORT).show();
                }
            });
        });
    }

    private String generateOutputPath(String prefix, String extension) {
        File outputDir = new File(ffmpegService.getOutputDirectory());
        if (!outputDir.exists()) {
            outputDir.mkdirs();
        }
        String timestamp = String.valueOf(System.currentTimeMillis());
        return new File(outputDir, prefix + "_" + timestamp + "." + extension).getAbsolutePath();
    }

    private String formatTime(long timeMs) {
        long seconds = (timeMs / 1000) % 60;
        long minutes = (timeMs / (1000 * 60)) % 60;
        long hours = (timeMs / (1000 * 60 * 60));
        
        if (hours > 0) {
            return String.format("%02d:%02d:%02d", hours, minutes, seconds);
        } else {
            return String.format("%02d:%02d", minutes, seconds);
        }
    }

    private String formatFileSize(long size) {
        if (size < 1024) {
            return size + " B";
        } else if (size < 1024 * 1024) {
            return String.format("%.1f KB", size / 1024.0);
        } else if (size < 1024 * 1024 * 1024) {
            return String.format("%.1f MB", size / (1024.0 * 1024));
        } else {
            return String.format("%.1f GB", size / (1024.0 * 1024 * 1024));
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        
        if (player != null) {
            player.release();
            player = null;
        }
        
        executor.shutdown();
        mainHandler.removeCallbacksAndMessages(null);
    }

    private void Log(String tag, String message) {
        android.util.Log.d(tag, message);
    }
}
