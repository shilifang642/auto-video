package com.mediaeditor.app.services;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.MediaRecorder;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.util.Log;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import com.google.mlkit.common.MlKitException;
import com.google.mlkit.common.model.DownloadConditions;
import com.google.mlkit.common.model.RemoteModelManager;
import com.google.mlkit.speech.recognition.BluetoothHeadset;
import com.google.mlkit.speech.recognition.SpeechRecognitionOptions;
import com.google.mlkit.speech.recognition.SpeechRecognizer;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class SpeechRecognitionService {
    private static final String TAG = "SpeechRecognitionService";
    private static final int PERMISSION_REQUEST_CODE = 101;
    
    private Activity activity;
    private SpeechRecognizer speechRecognizer;
    private SpeechRecognitionCallback callback;
    private Handler mainHandler;
    private boolean isListening = false;
    private String partialResult = "";
    private List<String> recognizedTexts = new ArrayList<>();

    public interface SpeechRecognitionCallback {
        void onReadyForSpeech();
        void onBeginningOfSpeech();
        void onPartialResults(String partialText);
        void onResults(String recognizedText);
        void onError(int errorCode, String errorMessage);
        void onEndOfSpeech();
    }

    public SpeechRecognitionService(Activity activity, SpeechRecognitionCallback callback) {
        this.activity = activity;
        this.callback = callback;
        this.mainHandler = new Handler(Looper.getMainLooper());
        initializeSpeechRecognizer();
    }

    private void initializeSpeechRecognizer() {
        if (!SpeechRecognizer.isRecognitionAvailable(activity)) {
            Log.e(TAG, "Speech recognition not available");
            return;
        }

        mainHandler.post(() -> {
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(activity);
            speechRecognizer.setRecognitionListener(new RecognitionListener() {
                @Override
                public void onReadyForSpeech(Bundle params) {
                    if (callback != null) {
                        callback.onReadyForSpeech();
                    }
                }

                @Override
                public void onBeginningOfSpeech() {
                    if (callback != null) {
                        callback.onBeginningOfSpeech();
                    }
                }

                @Override
                public void onRmsChanged(float rmsdB) {
                }

                @Override
                public void onBufferReceived(byte[] buffer) {
                }

                @Override
                public void onEndOfSpeech() {
                    if (callback != null) {
                        callback.onEndOfSpeech();
                    }
                }

                @Override
                public void onError(int error) {
                    String errorMessage = getErrorMessage(error);
                    Log.e(TAG, "Speech recognition error: " + error + " - " + errorMessage);
                    
                    if (callback != null) {
                        callback.onError(error, errorMessage);
                    }
                    
                    if (isListening && error != SpeechRecognizer.ERROR_NO_MATCH &&
                        error != SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                        restartListening();
                    }
                }

                @Override
                public void onResults(Bundle results) {
                    ArrayList<String> matches = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    
                    if (matches != null && !matches.isEmpty()) {
                        String recognizedText = matches.get(0);
                        recognizedTexts.add(recognizedText);
                        
                        if (callback != null) {
                            callback.onResults(recognizedText);
                        }
                        
                        Log.d(TAG, "Recognition result: " + recognizedText);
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
                        partialResult = matches.get(0);
                        
                        if (callback != null) {
                            callback.onPartialResults(partialResult);
                        }
                    }
                }

                @Override
                public void onEvent(int eventType, Bundle params) {
                    Log.d(TAG, "Speech recognition event: " + eventType);
                }
            });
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
                return "No recognition result matched";
            case SpeechRecognizer.ERROR_RECOGNIZER_BUSY:
                return "RecognitionService busy";
            case SpeechRecognizer.ERROR_SERVER:
                return "Server error";
            case SpeechRecognizer.ERROR_SPEECH_TIMEOUT:
                return "No speech input";
            default:
                return "Unknown error";
        }
    }

    public void startListening() {
        if (!hasAudioPermission()) {
            requestAudioPermission();
            return;
        }

        if (speechRecognizer == null) {
            Log.e(TAG, "SpeechRecognizer not initialized");
            return;
        }

        isListening = true;
        partialResult = "";
        
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, 
            RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault());
        intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5);
        intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        intent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2000);
        intent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1500);
        intent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 1000);

        try {
            speechRecognizer.startListening(intent);
            Log.d(TAG, "Started listening for speech");
        } catch (Exception e) {
            Log.e(TAG, "Error starting speech recognition", e);
            if (callback != null) {
                callback.onError(-1, e.getMessage());
            }
        }
    }

    public void stopListening() {
        isListening = false;
        
        if (speechRecognizer != null) {
            try {
                speechRecognizer.stopListening();
                Log.d(TAG, "Stopped listening for speech");
            } catch (Exception e) {
                Log.e(TAG, "Error stopping speech recognition", e);
            }
        }
    }

    private void restartListening() {
        mainHandler.postDelayed(() -> {
            if (isListening) {
                stopListening();
                startListening();
            }
        }, 500);
    }

    public boolean isListening() {
        return isListening;
    }

    public String getFullRecognizedText() {
        StringBuilder fullText = new StringBuilder();
        for (String text : recognizedTexts) {
            if (fullText.length() > 0) {
                fullText.append(" ");
            }
            fullText.append(text);
        }
        return fullText.toString();
    }

    public List<String> getRecognizedTexts() {
        return new ArrayList<>(recognizedTexts);
    }

    public void clearRecognizedTexts() {
        recognizedTexts.clear();
        partialResult = "";
    }

    private boolean hasAudioPermission() {
        return ContextCompat.checkSelfPermission(activity, 
            Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
    }

    private void requestAudioPermission() {
        ActivityCompat.requestPermissions(activity,
            new String[]{Manifest.permission.RECORD_AUDIO},
            PERMISSION_REQUEST_CODE
        );
    }

    public void downloadLanguageModel(String languageCode, DownloadCallback callback) {
        RemoteModelManager modelManager = RemoteModelManager.getInstance();
        
        com.google.mlkit.speech.recognition.SpeechRecognitionRemoteModel model = 
            com.google.mlkit.speech.recognition.SpeechRecognitionRemoteModel.Builder(languageCode).build();
        
        modelManager.isModelDownloaded(model)
            .addOnSuccessListener(isDownloaded -> {
                if (isDownloaded) {
                    callback.onModelReady();
                } else {
                    DownloadConditions conditions = new DownloadConditions.Builder()
                        .requireWifi()
                        .build();
                    
                    modelManager.download(model, conditions)
                        .addOnSuccessListener(aVoid -> {
                            Log.d(TAG, "Language model downloaded: " + languageCode);
                            callback.onModelReady();
                        })
                        .addOnFailureListener(e -> {
                            Log.e(TAG, "Failed to download language model", e);
                            callback.onModelError(e.getMessage());
                        });
                }
            })
            .addOnFailureListener(e -> {
                Log.e(TAG, "Error checking model download status", e);
                callback.onModelError(e.getMessage());
            });
    }

    public interface DownloadCallback {
        void onModelReady();
        void onModelError(String error);
    }

    public void release() {
        isListening = false;
        
        if (speechRecognizer != null) {
            try {
                speechRecognizer.destroy();
                speechRecognizer = null;
                Log.d(TAG, "SpeechRecognizer released");
            } catch (Exception e) {
                Log.e(TAG, "Error releasing SpeechRecognizer", e);
            }
        }
    }
}
