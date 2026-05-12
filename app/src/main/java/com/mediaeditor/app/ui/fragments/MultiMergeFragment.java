package com.mediaeditor.app.ui.fragments;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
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
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.mediaeditor.app.R;
import com.mediaeditor.app.ui.adapters.TrackAdapter;
import com.mediaeditor.app.services.FFmpegService;
import com.mediaeditor.app.models.MediaTrack;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MultiMergeFragment extends Fragment {
    private static final int PICK_VIDEO_REQUEST = 1004;
    private static final int PICK_AUDIO_REQUEST = 1005;
    
    private RecyclerView recyclerViewTracks;
    private TrackAdapter trackAdapter;
    private TextView tvTrackCount, tvMixInfo;
    private Button btnAddVideoTrack, btnAddAudioTrack, btnMixTracks, btnExport;
    private Spinner spinnerVideoCodec, spinnerAudioCodec;
    private LinearLayout layoutMixInfo;
    
    private FFmpegService ffmpegService;
    private ExecutorService executor;
    private Handler mainHandler;
    private List<MediaTrack> trackList = new ArrayList<>();
    private int trackCounter = 0;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                           @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_multi_merge, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        
        initializeViews(view);
        initializeServices();
        setupRecyclerView();
        setupListeners();
    }

    private void initializeViews(View view) {
        recyclerViewTracks = view.findViewById(R.id.recycler_view_tracks);
        tvTrackCount = view.findViewById(R.id.tv_track_count);
        tvMixInfo = view.findViewById(R.id.tv_mix_info);
        btnAddVideoTrack = view.findViewById(R.id.btn_add_video_track);
        btnAddAudioTrack = view.findViewById(R.id.btn_add_audio_track);
        btnMixTracks = view.findViewById(R.id.btn_mix_tracks);
        btnExport = view.findViewById(R.id.btn_export);
        spinnerVideoCodec = view.findViewById(R.id.spinner_video_codec);
        spinnerAudioCodec = view.findViewById(R.id.spinner_audio_codec);
        layoutMixInfo = view.findViewById(R.id.layout_mix_info);
        
        setupSpinners();
        updateTrackCount();
    }

    private void setupSpinners() {
        String[] videoCodecs = {"libx264 (H.264)", "libx265 (H.265)", "libvpx (VP8)", "libvpx-vp9 (VP9)"};
        ArrayAdapter<String> videoAdapter = new ArrayAdapter<>(
            requireContext(),
            android.R.layout.simple_spinner_item,
            videoCodecs
        );
        videoAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerVideoCodec.setAdapter(videoAdapter);
        
        String[] audioCodecs = {"aac", "libmp3lame (MP3)", "pcm_s16le (WAV)", "vorbis"};
        ArrayAdapter<String> audioAdapter = new ArrayAdapter<>(
            requireContext(),
            android.R.layout.simple_spinner_item,
            audioCodecs
        );
        audioAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerAudioCodec.setAdapter(audioAdapter);
    }

    private void initializeServices() {
        ffmpegService = new FFmpegService(requireContext());
        executor = Executors.newSingleThreadExecutor();
        mainHandler = new Handler(Looper.getMainLooper());
    }

    private void setupRecyclerView() {
        trackAdapter = new TrackAdapter(trackList, this);
        recyclerViewTracks.setLayoutManager(new LinearLayoutManager(requireContext()));
        recyclerViewTracks.setAdapter(trackAdapter);
    }

    private void setupListeners() {
        btnAddVideoTrack.setOnClickListener(v -> openMediaPicker("video"));
        
        btnAddAudioTrack.setOnClickListener(v -> openMediaPicker("audio"));
        
        btnMixTracks.setOnClickListener(v -> {
            if (trackList.size() >= 2) {
                mixTracks();
            } else {
                Toast.makeText(requireContext(), 
                    "Add at least 2 tracks to mix", Toast.LENGTH_SHORT).show();
            }
        });
        
        btnExport.setOnClickListener(v -> {
            if (!trackList.isEmpty()) {
                exportMergedMedia();
            } else {
                Toast.makeText(requireContext(), 
                    "No tracks to export", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void openMediaPicker(String type) {
        Intent intent = new Intent(Intent.ACTION_PICK);
        if (type.equals("video")) {
            intent.setType("video/*");
        } else {
            intent.setType("audio/*");
        }
        
        int requestCode = type.equals("video") ? PICK_VIDEO_REQUEST : PICK_AUDIO_REQUEST;
        startActivityForResult(Intent.createChooser(intent, getString(R.string.select_media)), 
            requestCode);
    }

    @Override
    public void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        
        if (resultCode == getActivity().RESULT_OK && data != null) {
            Uri mediaUri = data.getData();
            if (mediaUri != null) {
                String mediaPath = getPathFromUri(mediaUri);
                
                if (requestCode == PICK_VIDEO_REQUEST) {
                    addVideoTrack(mediaPath);
                } else if (requestCode == PICK_AUDIO_REQUEST) {
                    addAudioTrack(mediaPath);
                }
            }
        }
    }

    private String getPathFromUri(Uri uri) {
        String path = null;
        String[] projection;
        
        if (uri.toString().contains("video")) {
            projection = new String[]{android.provider.MediaStore.Video.Media.DATA};
        } else {
            projection = new String[]{android.provider.MediaStore.Audio.Media.DATA};
        }
        
        try {
            android.database.Cursor cursor = requireContext().getContentResolver()
                .query(uri, projection, null, null, null);
            if (cursor != null && cursor.moveToFirst()) {
                int columnIndex = cursor.getColumnIndexOrThrow(projection[0]);
                path = cursor.getString(columnIndex);
                cursor.close();
            }
        } catch (Exception e) {
            e.printStackTrace();
            path = uri.getPath();
        }
        
        return path;
    }

    private void addVideoTrack(String videoPath) {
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
            
            MediaTrack track = new MediaTrack();
            track.setId(++trackCounter);
            track.setFilePath(videoPath);
            track.setType(MediaTrack.TYPE_VIDEO);
            track.setDuration(Long.parseLong(durationStr));
            track.setName(new File(videoPath).getName());
            track.setVolume(1.0f);
            
            trackList.add(track);
            trackAdapter.notifyDataSetChanged();
            updateTrackCount();
            
            retriever.release();
            
            Toast.makeText(requireContext(), "Video track added", Toast.LENGTH_SHORT).show();
            
        } catch (Exception e) {
            android.util.Log.e("MultiMergeFragment", "Error adding video track", e);
            Toast.makeText(requireContext(), "Error adding video track", Toast.LENGTH_SHORT).show();
        }
    }

    private void addAudioTrack(String audioPath) {
        try {
            MediaMetadataRetriever retriever = new MediaMetadataRetriever();
            retriever.setDataSource(audioPath);
            
            String durationStr = retriever.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_DURATION
            );
            
            MediaTrack track = new MediaTrack();
            track.setId(++trackCounter);
            track.setFilePath(audioPath);
            track.setType(MediaTrack.TYPE_AUDIO);
            track.setDuration(Long.parseLong(durationStr));
            track.setName(new File(audioPath).getName());
            track.setVolume(1.0f);
            
            trackList.add(track);
            trackAdapter.notifyDataSetChanged();
            updateTrackCount();
            
            retriever.release();
            
            Toast.makeText(requireContext(), "Audio track added", Toast.LENGTH_SHORT).show();
            
        } catch (Exception e) {
            android.util.Log.e("MultiMergeFragment", "Error adding audio track", e);
            Toast.makeText(requireContext(), "Error adding audio track", Toast.LENGTH_SHORT).show();
        }
    }

    private void updateTrackCount() {
        int videoCount = 0;
        int audioCount = 0;
        
        for (MediaTrack track : trackList) {
            if (track.getType() == MediaTrack.TYPE_VIDEO) {
                videoCount++;
            } else {
                audioCount++;
            }
        }
        
        tvTrackCount.setText(String.format("Tracks: %d (Video: %d, Audio: %d)", 
            trackList.size(), videoCount, audioCount));
        
        if (trackList.size() >= 2) {
            btnMixTracks.setEnabled(true);
        } else {
            btnMixTracks.setEnabled(false);
        }
    }

    private void mixTracks() {
        List<String> videoPaths = new ArrayList<>();
        List<String> audioPaths = new ArrayList<>();
        List<Float> volumes = new ArrayList<>();
        
        for (MediaTrack track : trackList) {
            if (track.getType() == MediaTrack.TYPE_VIDEO) {
                videoPaths.add(track.getFilePath());
            } else {
                audioPaths.add(track.getFilePath());
            }
            volumes.add(track.getVolume());
        }
        
        Toast.makeText(requireContext(), R.string.processing, Toast.LENGTH_SHORT).show();
        
        executor.execute(() -> {
            String outputPath = generateOutputPath("mixed_media", "mp4");
            boolean success = false;
            
            if (!videoPaths.isEmpty() && !audioPaths.isEmpty()) {
                String mergedVideoPath = generateOutputPath("merged_video", "mp4");
                boolean videoMerged = ffmpegService.mergeVideos(videoPaths, mergedVideoPath);
                
                if (videoMerged) {
                    if (audioPaths.size() > 1) {
                        String mergedAudioPath = generateOutputPath("merged_audio", "wav");
                        boolean audioMerged = ffmpegService.mergeAudioFiles(audioPaths, mergedAudioPath);
                        
                        if (audioMerged) {
                            success = ffmpegService.overlayAudioOnVideo(
                                mergedVideoPath, mergedAudioPath, outputPath, 1.0f
                            );
                        }
                    } else {
                        success = ffmpegService.overlayAudioOnVideo(
                            mergedVideoPath, audioPaths.get(0), outputPath, 1.0f
                        );
                    }
                }
            } else if (!videoPaths.isEmpty()) {
                success = ffmpegService.mergeVideos(videoPaths, outputPath);
            } else if (!audioPaths.isEmpty()) {
                if (audioPaths.size() > 1) {
                    success = ffmpegService.mixAudioTracks(audioPaths, volumes, outputPath);
                } else {
                    outputPath = audioPaths.get(0);
                    success = true;
                }
            }
            
            mainHandler.post(() -> {
                if (success) {
                    Toast.makeText(requireContext(), 
                        "Tracks mixed: " + outputPath, Toast.LENGTH_LONG).show();
                    updateMixInfo(outputPath);
                } else {
                    Toast.makeText(requireContext(), R.string.error, Toast.LENGTH_SHORT).show();
                }
            });
        });
    }

    private void exportMergedMedia() {
        Toast.makeText(requireContext(), R.string.processing, Toast.LENGTH_SHORT).show();
        
        executor.execute(() -> {
            List<String> videoPaths = new ArrayList<>();
            List<String> audioPaths = new ArrayList<>();
            
            for (MediaTrack track : trackList) {
                if (track.getType() == MediaTrack.TYPE_VIDEO) {
                    videoPaths.add(track.getFilePath());
                } else {
                    audioPaths.add(track.getFilePath());
                }
            }
            
            String outputPath = generateOutputPath("export", "mp4");
            boolean success = false;
            
            if (!videoPaths.isEmpty() && !audioPaths.isEmpty()) {
                String mergedVideoPath = generateOutputPath("temp_video", "mp4");
                String mergedAudioPath = generateOutputPath("temp_audio", "wav");
                
                boolean videoMerged = ffmpegService.mergeVideos(videoPaths, mergedVideoPath);
                boolean audioMerged = ffmpegService.mergeAudioFiles(audioPaths, mergedAudioPath);
                
                if (videoMerged && audioMerged) {
                    success = ffmpegService.overlayAudioOnVideo(
                        mergedVideoPath, mergedAudioPath, outputPath, 1.0f
                    );
                }
            } else if (!videoPaths.isEmpty()) {
                success = ffmpegService.mergeVideos(videoPaths, outputPath);
            } else if (!audioPaths.isEmpty()) {
                success = ffmpegService.mergeAudioFiles(audioPaths, outputPath);
            }
            
            mainHandler.post(() -> {
                if (success) {
                    Toast.makeText(requireContext(), 
                        "Exported: " + outputPath, Toast.LENGTH_LONG).show();
                } else {
                    Toast.makeText(requireContext(), R.string.error, Toast.LENGTH_SHORT).show();
                }
            });
        });
    }

    private void updateMixInfo(String outputPath) {
        try {
            MediaMetadataRetriever retriever = new MediaMetadataRetriever();
            retriever.setDataSource(outputPath);
            
            String durationStr = retriever.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_DURATION
            );
            String hasAudio = retriever.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO
            );
            
            String info = String.format("Mixed Output:\nDuration: %s\nTracks: %d",
                formatTime(Long.parseLong(durationStr)), trackList.size());
            
            tvMixInfo.setText(info);
            layoutMixInfo.setVisibility(View.VISIBLE);
            
            retriever.release();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public void removeTrack(int position) {
        if (position >= 0 && position < trackList.size()) {
            trackList.remove(position);
            trackAdapter.notifyDataSetChanged();
            updateTrackCount();
        }
    }

    public void updateTrackVolume(int position, float volume) {
        if (position >= 0 && position < trackList.size()) {
            trackList.get(position).setVolume(volume);
        }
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

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        executor.shutdown();
        mainHandler.removeCallbacksAndMessages(null);
    }
}
