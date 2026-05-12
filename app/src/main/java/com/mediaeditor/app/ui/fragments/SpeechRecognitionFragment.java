package com.mediaeditor.app.ui.fragments;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.mediaeditor.app.R;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class SpeechRecognitionFragment extends Fragment {
    private static final int PERMISSION_REQUEST_CODE = 102;
    private static final int PICK_VIDEO_REQUEST = 1003;
    
    private VideoView videoView;
    private TextView tvRecognizedText, tvStatus, tvVideoInfo;
    private Button btnSelectVideo, btnStartRecognition, btnStopRecognition, btnSaveText;
    private FloatingActionButton fabMic;
    private ScrollView scrollViewText;
    private LinearLayout layoutVideoInfo;
    
    private SpeechRecognizer speechRecognizer;
    private boolean isListening = false;
    private StringBuilder fullRecognizedText = new StringBuilder();
    private String currentVideoPath;
    private Handler mainHandler;
    private List<String> recognizedSegments = new ArrayList<>();

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                           @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_speech_recognition, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        
        initializeViews(view);
        initializeSpeechRecognizer();
        setupListeners();
    }

    private void initializeViews(View view) {
        videoView = view.findViewById(R.id.video_view);
        tvRecognizedText = view.findViewById(R.id.tv_recognized_text);
        tvStatus = view.findViewById(R.id.tv_status);
        tvVideoInfo = view.findViewById(R.id.tv_video_info);
        btnSelectVideo = view.findViewById(R.id.btn_select_video);
        btnStartRecognition = view.findViewById(R.id.btn_start_recognition);
        btnStopRecognition = view.findViewById(R.id.btn_stop_recognition);
        btnSaveText = view.findViewById(R.id.btn_save_text);
        fabMic = view.findViewById(R.id.fab_mic);
        scrollViewText = view.findViewById(R.id.scroll_view_text);
        layoutVideoInfo = view.findViewById(R.id.layout_video_info);
        
        mainHandler = new Handler(Looper.getMainLooper());
        
        updateStatus("Ready");
    }

    private void initializeSpeechRecognizer() {
        if (!SpeechRecognizer.isRecognitionAvailable(requireContext())) {
            updateStatus("Speech recognition not available");
            return;
        }
        
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(requireContext());
        speechRecognizer.setRecognitionListener(new RecognitionListener() {
            @Override
            public void onReadyForSpeech(Bundle params) {
                updateStatus("Ready for speech");
                isListening = true;
                updateMicButton(true);
            }

            @Override
            public void onBeginningOfSpeech() {
                updateStatus("Speaking...");
            }

            @Override
            public void onRmsChanged(float rmsdB) {
            }

            @Override
            public void onBufferReceived(byte[] buffer) {
            }

            @Override
            public void onEndOfSpeech() {
                updateStatus("Processing...");
            }

            @Override
            public void onError(int error) {
                String errorMessage = getErrorMessage(error);
                updateStatus("Error: " + errorMessage);
                android.util.Log.e("SpeechRecognition", "Error: " + error);
                
                if (isListening && error != SpeechRecognizer.ERROR_NO_MATCH &&
                    error != SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                    restartListening();
                }
            }

            @Override
            public void onResults(Bundle results) {
                ArrayList<String> matches = results.getStringArrayList(
                    SpeechRecognizer.RESULTS_RECOGNITION
                );
                
                if (matches != null && !matches.isEmpty()) {
                    String recognized = matches.get(0);
                    addRecognizedText(recognized);
                    recognizedSegments.add(recognized);
                }
                
                if (isListening) {
                    restartListening();
                }
            }

            @Override
            public void onPartialResults(Bundle partialResults) {
                ArrayList<String> matches = partialResults.getStringArrayList(
                    SpeechRecognizer.RESULTS_RECOGNITION
                );
                
                if (matches != null && !matches.isEmpty()) {
                    mainHandler.post(() -> {
                        tvRecognizedText.append("\n[Partial: " + matches.get(0) + "]");
                        scrollViewText.fullScroll(View.FOCUS_DOWN);
                    });
                }
            }

            @Override
            public void onEvent(int eventType, Bundle params) {
            }
        });
    }

    private String getErrorMessage(int errorCode) {
        switch (errorCode) {
            case SpeechRecognizer.ERROR_AUDIO:
                return "Audio recording error";
            case SpeechRecognizer.ERROR_CLIENT:
                return "Client side error";
            case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS:
                return "Insufficient permissions";
            case SpeechRecognizer.ERROR_NETWORK:
                return "Network error";
            case SpeechRecognizer.ERROR_NETWORK_TIMEOUT:
                return "Network timeout";
            case SpeechRecognizer.ERROR_NO_MATCH:
                return "No speech recognized";
            case SpeechRecognizer.ERROR_RECOGNIZER_BUSY:
                return "Recognition service busy";
            case SpeechRecognizer.ERROR_SERVER:
                return "Server error";
            case SpeechRecognizer.ERROR_SPEECH_TIMEOUT:
                return "No speech input";
            default:
                return "Unknown error";
        }
    }

    private void setupListeners() {
        btnSelectVideo.setOnClickListener(v -> openVideoPicker());
        
        btnStartRecognition.setOnClickListener(v -> startRecognition());
        btnStopRecognition.setOnClickListener(v -> stopRecognition());
        btnSaveText.setOnClickListener(v -> saveRecognizedText());
        
        fabMic.setOnClickListener(v -> {
            if (isListening) {
                stopRecognition();
            } else {
                startRecognition();
            }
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
                currentVideoPath = getPathFromUri(videoUri);
                loadVideo(currentVideoPath);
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

    private void loadVideo(String videoPath) {
        try {
            MediaMetadataRetriever retriever = new MediaMetadataRetriever();
            retriever.setDataSource(videoPath);
            
            String durationStr = retriever.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_DURATION
            );
            String width = retriever.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH
            );
            String height = retriever.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT
            );
            
            File videoFile = new File(videoPath);
            String fileSize = formatFileSize(videoFile.length());
            
            String info = String.format("Duration: %s | Resolution: %s x %s | Size: %s",
                formatTime(Long.parseLong(durationStr)), width, height, fileSize);
            tvVideoInfo.setText(info);
            layoutVideoInfo.setVisibility(View.VISIBLE);
            
            retriever.release();
            
            videoView.setVideoPath(videoPath);
            
        } catch (Exception e) {
            android.util.Log.e("SpeechRecognition", "Error loading video", e);
            Toast.makeText(requireContext(), "Error loading video", Toast.LENGTH_SHORT).show();
        }
    }

    private void checkPermissions() {
        if (ContextCompat.checkSelfPermission(requireContext(), 
            Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            
            ActivityCompat.requestPermissions(requireActivity(),
                new String[]{Manifest.permission.RECORD_AUDIO},
                PERMISSION_REQUEST_CODE
            );
            return false;
        }
        return true;
    }

    private void startRecognition() {
        if (!checkPermissions()) {
            Toast.makeText(requireContext(), R.string.permission_denied, Toast.LENGTH_SHORT).show();
            return;
        }
        
        if (speechRecognizer == null) {
            Toast.makeText(requireContext(), "Speech recognition not available", 
                Toast.LENGTH_SHORT).show();
            return;
        }
        
        fullRecognizedText.setLength(0);
        recognizedSegments.clear();
        
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, 
            RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault());
        intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5);
        intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        intent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2000);
        intent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1500);
        
        try {
            speechRecognizer.startListening(intent);
            updateStatus("Listening...");
        } catch (Exception e) {
            android.util.Log.e("SpeechRecognition", "Error starting recognition", e);
            Toast.makeText(requireContext(), "Error starting recognition", 
                Toast.LENGTH_SHORT).show();
        }
    }

    private void stopRecognition() {
        if (speechRecognizer != null) {
            speechRecognizer.stopListening();
            isListening = false;
            updateStatus("Stopped");
            updateMicButton(false);
        }
    }

    private void restartListening() {
        mainHandler.postDelayed(() -> {
            if (isListening) {
                stopRecognition();
                startRecognition();
            }
        }, 500);
    }

    private void addRecognizedText(String text) {
        mainHandler.post(() -> {
            if (fullRecognizedText.length() > 0) {
                fullRecognizedText.append("\n");
            }
            fullRecognizedText.append(text);
            tvRecognizedText.setText(fullRecognizedText.toString());
            scrollViewText.fullScroll(View.FOCUS_DOWN);
        });
    }

    private void updateStatus(String status) {
        mainHandler.post(() -> {
            tvStatus.setText(status);
        });
    }

    private void updateMicButton(boolean listening) {
        mainHandler.post(() -> {
            if (listening) {
                fabMic.setImageResource(android.R.drawable.ic_media_pause);
                fabMic.setBackgroundTintList(
                    ContextCompat.getColorStateList(requireContext(), android.R.color.holo_red_light)
                );
            } else {
                fabMic.setImageResource(android.R.drawable.ic_btn_speak_now);
                fabMic.setBackgroundTintList(
                    ContextCompat.getColorStateList(requireContext(), android.R.color.holo_blue_light)
                );
            }
        });
    }

    private void saveRecognizedText() {
        if (fullRecognizedText.length() == 0) {
            Toast.makeText(requireContext(), "No text to save", Toast.LENGTH_SHORT).show();
            return;
        }
        
        try {
            File outputDir = requireContext().getExternalFilesDir(android.os.Environment.DIRECTORY_DOCUMENTS);
            File mediaDir = new File(outputDir, "MediaEditor");
            if (!mediaDir.exists()) {
                mediaDir.mkdirs();
            }
            
            String timestamp = String.valueOf(System.currentTimeMillis());
            File outputFile = new File(mediaDir, "recognized_text_" + timestamp + ".txt");
            
            FileWriter writer = new FileWriter(outputFile);
            writer.write("Speech Recognition Results\n");
            writer.write("==========================\n\n");
            writer.write(fullRecognizedText.toString());
            writer.close();
            
            Toast.makeText(requireContext(), 
                "Text saved: " + outputFile.getAbsolutePath(), Toast.LENGTH_LONG).show();
            
        } catch (IOException e) {
            android.util.Log.e("SpeechRecognition", "Error saving text", e);
            Toast.makeText(requireContext(), "Error saving text", Toast.LENGTH_SHORT).show();
        }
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
        } else {
            return String.format("%.1f MB", size / (1024.0 * 1024));
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        
        if (speechRecognizer != null) {
            speechRecognizer.destroy();
            speechRecognizer = null;
        }
        
        mainHandler.removeCallbacksAndMessages(null);
    }
}
