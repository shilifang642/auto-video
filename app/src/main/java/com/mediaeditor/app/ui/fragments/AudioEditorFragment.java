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
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.slider.Slider;
import com.mediaeditor.app.R;
import com.mediaeditor.app.services.FFmpegService;
import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class AudioEditorFragment extends Fragment implements MainActivity.MediaSelectionListener {
    private static final int PICK_AUDIO_REQUEST = 1002;
    
    private ImageView ivWaveform;
    private TextView tvAudioInfo, tvCurrentTime, tvTotalTime;
    private SeekBar seekBar;
    private Button btnSelectAudio, btnTrim, btnMerge, btnConvert, btnEffect;
    private Spinner spinnerFormat, spinnerEffect;
    private Slider sliderVolume;
    private String currentAudioPath;
    private long audioDuration;
    private FFmpegService ffmpegService;
    private ExecutorService executor;
    private Handler mainHandler;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                           @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_audio_editor, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        
        initializeViews(view);
        initializeServices();
        setupListeners();
    }

    private void initializeViews(View view) {
        ivWaveform = view.findViewById(R.id.iv_waveform);
        tvAudioInfo = view.findViewById(R.id.tv_audio_info);
        tvCurrentTime = view.findViewById(R.id.tv_current_time);
        tvTotalTime = view.findViewById(R.id.tv_total_time);
        seekBar = view.findViewById(R.id.seek_bar);
        btnSelectAudio = view.findViewById(R.id.btn_select_audio);
        btnTrim = view.findViewById(R.id.btn_trim);
        btnMerge = view.findViewById(R.id.btn_merge);
        btnConvert = view.findViewById(R.id.btn_convert);
        btnEffect = view.findViewById(R.id.btn_effect);
        spinnerFormat = view.findViewById(R.id.spinner_format);
        spinnerEffect = view.findViewById(R.id.spinner_effect);
        sliderVolume = view.findViewById(R.id.slider_volume);
        
        setupSpinners();
        setupSlider();
    }

    private void setupSpinners() {
        String[] formats = {"wav", "mp3", "aac"};
        ArrayAdapter<String> formatAdapter = new ArrayAdapter<>(
            requireContext(),
            android.R.layout.simple_spinner_item,
            formats
        );
        formatAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerFormat.setAdapter(formatAdapter);
        
        String[] effects = {"None", "Fade In", "Fade Out", "Echo", "Reverb", "Reverse"};
        ArrayAdapter<String> effectAdapter = new ArrayAdapter<>(
            requireContext(),
            android.R.layout.simple_spinner_item,
            effects
        );
        effectAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerEffect.setAdapter(effectAdapter);
    }

    private void setupSlider() {
        sliderVolume.setValue(1.0f);
        sliderVolume.setLabelFormatter(value -> String.format("%.0f%%", value * 100));
    }

    private void initializeServices() {
        ffmpegService = new FFmpegService(requireContext());
        executor = Executors.newSingleThreadExecutor();
        mainHandler = new Handler(Looper.getMainLooper());
    }

    private void setupListeners() {
        btnSelectAudio.setOnClickListener(v -> openAudioPicker());
        
        btnTrim.setOnClickListener(v -> {
            if (currentAudioPath != null) {
                openTrimDialog();
            } else {
                Toast.makeText(requireContext(), R.string.no_media_selected, Toast.LENGTH_SHORT).show();
            }
        });
        
        btnMerge.setOnClickListener(v -> {
            Toast.makeText(requireContext(), "Select multiple audio files to merge", 
                Toast.LENGTH_SHORT).show();
        });
        
        btnConvert.setOnClickListener(v -> {
            if (currentAudioPath != null) {
                convertAudioFormat();
            } else {
                Toast.makeText(requireContext(), R.string.no_media_selected, Toast.LENGTH_SHORT).show();
            }
        });
        
        btnEffect.setOnClickListener(v -> {
            if (currentAudioPath != null) {
                applyAudioEffect();
            } else {
                Toast.makeText(requireContext(), R.string.no_media_selected, Toast.LENGTH_SHORT).show();
            }
        });
        
        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) {
                    updateCurrentTime(progress);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {}
        });
    }

    private void openAudioPicker() {
        Intent intent = new Intent(Intent.ACTION_PICK);
        intent.setType("audio/*");
        startActivityForResult(Intent.createChooser(intent, getString(R.string.select_media)), 
            PICK_AUDIO_REQUEST);
    }

    @Override
    public void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        
        if (requestCode == PICK_AUDIO_REQUEST && resultCode == getActivity().RESULT_OK && data != null) {
            Uri audioUri = data.getData();
            if (audioUri != null) {
                String audioPath = getPathFromUri(audioUri);
                onMediaSelected(audioPath);
            }
        }
    }

    private String getPathFromUri(Uri uri) {
        String path = null;
        String[] projection = {android.provider.MediaStore.Audio.Media.DATA};
        
        try {
            android.database.Cursor cursor = requireContext().getContentResolver()
                .query(uri, projection, null, null, null);
            if (cursor != null && cursor.moveToFirst()) {
                int columnIndex = cursor.getColumnIndexOrThrow(
                    android.provider.MediaStore.Audio.Media.DATA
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
        if (path != null && (path.endsWith(".mp3") || path.endsWith(".wav") || 
            path.endsWith(".aac") || path.endsWith(".m4a") || path.endsWith(".ogg"))) {
            currentAudioPath = path;
            loadAudio(path);
        }
    }

    private void loadAudio(String audioPath) {
        try {
            MediaMetadataRetriever retriever = new MediaMetadataRetriever();
            retriever.setDataSource(audioPath);
            
            String durationStr = retriever.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_DURATION
            );
            audioDuration = durationStr != null ? Long.parseLong(durationStr) : 0;
            
            File audioFile = new File(audioPath);
            String fileSize = formatFileSize(audioFile.length());
            String info = String.format("Duration: %s | Size: %s", 
                formatTime(audioDuration), fileSize);
            tvAudioInfo.setText(info);
            tvAudioInfo.setVisibility(View.VISIBLE);
            
            retriever.release();
            
            seekBar.setMax((int) audioDuration);
            tvTotalTime.setText(formatTime(audioDuration));
            
            generateWaveformVisualization();
            
        } catch (Exception e) {
            android.util.Log.e("AudioEditorFragment", "Error loading audio", e);
            Toast.makeText(requireContext(), "Error loading audio", Toast.LENGTH_SHORT).show();
        }
    }

    private void generateWaveformVisualization() {
        Bitmap bitmap = Bitmap.createBitmap(800, 200, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        
        Paint paint = new Paint();
        paint.setColor(0xFF2196F3);
        paint.setStrokeWidth(2);
        paint.setStyle(Paint.Style.STROKE);
        
        Paint bgPaint = new Paint();
        bgPaint.setColor(0xFFF5F5F5);
        bgPaint.setStyle(Paint.Style.FILL);
        canvas.drawRect(0, 0, 800, 200, bgPaint);
        
        int centerY = 100;
        for (int x = 0; x < 800; x += 4) {
            double height = Math.random() * 150 + 10;
            canvas.drawLine(x, centerY - (float)(height / 2), x, 
                centerY + (float)(height / 2), paint);
        }
        
        ivWaveform.setImageBitmap(bitmap);
        ivWaveform.setVisibility(View.VISIBLE);
    }

    private void updateCurrentTime(long timeMs) {
        tvCurrentTime.setText(formatTime(timeMs));
    }

    private void openTrimDialog() {
        EditText etStartTime = new EditText(requireContext());
        EditText etEndTime = new EditText(requireContext());
        
        etStartTime.setHint("Start time (HH:MM:SS)");
        etEndTime.setHint("End time (HH:MM:SS)");
        etEndTime.setText(formatTime(audioDuration));
        
        new android.app.AlertDialog.Builder(requireContext())
            .setTitle("Trim Audio")
            .setMessage("Enter start and end time")
            .setView(etStartTime)
            .setView(etEndTime)
            .setPositiveButton("Trim", (dialog, which) -> {
                trimAudio(etStartTime.getText().toString(), etEndTime.getText().toString());
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    private void trimAudio(String startTimeStr, String endTimeStr) {
        Toast.makeText(requireContext(), R.string.processing, Toast.LENGTH_SHORT).show();
        
        executor.execute(() -> {
            long startMs = parseTimeToMs(startTimeStr);
            long endMs = parseTimeToMs(endTimeStr);
            
            if (endMs <= startMs) {
                mainHandler.post(() -> {
                    Toast.makeText(requireContext(), 
                        "End time must be after start time", Toast.LENGTH_SHORT).show();
                });
                return;
            }
            
            String outputPath = generateOutputPath("trimmed_audio", "wav");
            boolean success = ffmpegService.trimMedia(currentAudioPath, outputPath, 
                startMs, endMs, true);
            
            mainHandler.post(() -> {
                if (success) {
                    Toast.makeText(requireContext(), 
                        "Audio trimmed: " + outputPath, Toast.LENGTH_LONG).show();
                    loadAudio(outputPath);
                } else {
                    Toast.makeText(requireContext(), R.string.error, Toast.LENGTH_SHORT).show();
                }
            });
        });
    }

    private void convertAudioFormat() {
        String targetFormat = spinnerFormat.getSelectedItem().toString();
        Toast.makeText(requireContext(), R.string.processing, Toast.LENGTH_SHORT).show();
        
        executor.execute(() -> {
            String outputPath = generateOutputPath("converted_audio", targetFormat);
            boolean success = ffmpegService.convertAudioFormat(currentAudioPath, outputPath, targetFormat);
            
            mainHandler.post(() -> {
                if (success) {
                    Toast.makeText(requireContext(), 
                        "Audio converted: " + outputPath, Toast.LENGTH_LONG).show();
                    loadAudio(outputPath);
                } else {
                    Toast.makeText(requireContext(), R.string.error, Toast.LENGTH_SHORT).show();
                }
            });
        });
    }

    private void applyAudioEffect() {
        String effect = spinnerEffect.getSelectedItem().toString().toLowerCase();
        
        if (effect.equals("none")) {
            Toast.makeText(requireContext(), "Select an effect", Toast.LENGTH_SHORT).show();
            return;
        }
        
        Toast.makeText(requireContext(), R.string.processing, Toast.LENGTH_SHORT).show();
        
        executor.execute(() -> {
            String outputPath = generateOutputPath("effect_" + effect, "wav");
            boolean success = ffmpegService.applyAudioEffect(currentAudioPath, outputPath, effect);
            
            mainHandler.post(() -> {
                if (success) {
                    Toast.makeText(requireContext(), 
                        "Effect applied: " + outputPath, Toast.LENGTH_LONG).show();
                    loadAudio(outputPath);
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

    private String formatFileSize(long size) {
        if (size < 1024) {
            return size + " B";
        } else if (size < 1024 * 1024) {
            return String.format("%.1f KB", size / 1024.0);
        } else {
            return String.format("%.1f MB", size / (1024.0 * 1024));
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        executor.shutdown();
        mainHandler.removeCallbacksAndMessages(null);
    }
}
