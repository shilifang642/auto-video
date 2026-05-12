package com.mediaeditor.app.services;

import android.content.Context;
import android.os.Environment;
import android.util.Log;
import com.arthenica.ffmpegkit.FFmpegKit;
import com.arthenica.ffmpegkit.FFmpegKitConfig;
import com.arthenica.ffmpegkit.ReturnCode;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

public class FFmpegService {
    private static final String TAG = "FFmpegService";
    private Context context;
    private String outputDirectory;

    public FFmpegService(Context context) {
        this.context = context;
        setupOutputDirectory();
    }

    private void setupOutputDirectory() {
        File mediaDir = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES);
        File outputDir = new File(mediaDir, "MediaEditor");
        if (!outputDir.exists()) {
            outputDir.mkdirs();
        }
        outputDirectory = outputDir.getAbsolutePath();
    }

    public String getOutputDirectory() {
        return outputDirectory;
    }

    public boolean trimMedia(String inputPath, String outputPath, long startMs, long endMs, boolean withAudio) {
        String startTime = formatTime(startMs);
        String duration = formatTime(endMs - startMs);
        
        String command;
        if (withAudio) {
            command = String.format(
                "-i \"%s\" -ss %s -t %s -c:v libx264 -c:a aac -strict experimental \"%s\"",
                inputPath, startTime, duration, outputPath
            );
        } else {
            command = String.format(
                "-i \"%s\" -ss %s -t %s -c:v libx264 -an \"%s\"",
                inputPath, startTime, duration, outputPath
            );
        }
        
        return executeFFmpegCommand(command);
    }

    public boolean mergeVideos(List<String> inputPaths, String outputPath) {
        String concatFilePath = createConcatFile(inputPaths);
        if (concatFilePath == null) {
            return false;
        }
        
        String command = String.format(
            "-f concat -safe 0 -i \"%s\" -c:v libx264 -c:a aac \"%s\"",
            concatFilePath, outputPath
        );
        
        return executeFFmpegCommand(command);
    }

    public boolean mergeAudioFiles(List<String> inputPaths, String outputPath) {
        String concatFilePath = createConcatFile(inputPaths);
        if (concatFilePath == null) {
            return false;
        }
        
        String command = String.format(
            "-f concat -safe 0 -i \"%s\" -c:a pcm_s16le \"%s\"",
            concatFilePath, outputPath
        );
        
        return executeFFmpegCommand(command);
    }

    public boolean mixAudioTracks(List<String> audioPaths, List<Float> volumes, String outputPath) {
        if (audioPaths.size() != volumes.size() || audioPaths.isEmpty()) {
            return false;
        }

        StringBuilder commandBuilder = new StringBuilder();
        for (int i = 0; i < audioPaths.size(); i++) {
            commandBuilder.append(String.format("-i \"%s\" ", audioPaths.get(i)));
        }
        
        StringBuilder filterBuilder = new StringBuilder();
        filterBuilder.append("-filter_complex \"");
        
        for (int i = 0; i < audioPaths.size(); i++) {
            if (i > 0) {
                filterBuilder.append("[");
                filterBuilder.append(i - 1);
                filterBuilder.append(":a]");
            }
            filterBuilder.append("[");
            filterBuilder.append(i);
            filterBuilder.append(":a]amix=inputs=");
            filterBuilder.append(audioPaths.size());
            filterBuilder.append(":duration=longest:dropout_transition=2");
            filterBuilder.append(String.format(":weights=", volumes.get(i)));
        }
        filterBuilder.append("\" ");
        
        String command = commandBuilder.toString() + filterBuilder.toString() + 
                        String.format("-c:a aac \"%s\"", outputPath);
        
        return executeFFmpegCommand(command);
    }

    public boolean overlayVideoOnVideo(String backgroundPath, String overlayPath, 
                                      String outputPath, String position) {
        String filter;
        switch (position) {
            case "top-left":
                filter = "[0:v][1:v]overlay=0:0";
                break;
            case "top-right":
                filter = "[0:v][1:v]overlay=main_w-overlay_w:0";
                break;
            case "bottom-left":
                filter = "[0:v][1:v]overlay=0:main_h-overlay_h";
                break;
            case "bottom-right":
                filter = "[0:v][1:v]overlay=main_w-overlay_w:main_h-overlay_h";
                break;
            case "center":
            default:
                filter = "[0:v][1:v]overlay=(main_w-overlay_w)/2:(main_h-overlay_h)/2";
                break;
        }
        
        String command = String.format(
            "-i \"%s\" -i \"%s\" -filter_complex \"%s\" -c:a copy \"%s\"",
            backgroundPath, overlayPath, filter, outputPath
        );
        
        return executeFFmpegCommand(command);
    }

    public boolean overlayAudioOnVideo(String videoPath, String audioPath, 
                                      String outputPath, float audioVolume) {
        String command = String.format(
            "-i \"%s\" -i \"%s\" -filter_complex \"[1:a]volume=%.1f[a]\" -map 0:v -map \"[a]\" -c:v copy -c:a aac \"%s\"",
            videoPath, audioPath, audioVolume, outputPath
        );
        
        return executeFFmpegCommand(command);
    }

    public boolean extractAudio(String videoPath, String outputPath) {
        String command = String.format(
            "-i \"%s\" -vn -c:a pcm_s16le -ar 44100 -ac 2 \"%s\"",
            videoPath, outputPath
        );
        
        return executeFFmpegCommand(command);
    }

    public boolean convertAudioFormat(String inputPath, String outputPath, String format) {
        String codec;
        switch (format.toLowerCase()) {
            case "mp3":
                codec = "libmp3lame";
                break;
            case "aac":
                codec = "aac";
                break;
            case "wav":
            default:
                codec = "pcm_s16le";
                break;
        }
        
        String command = String.format(
            "-i \"%s\" -acodec %s -ar 44100 \"%s\"",
            inputPath, codec, outputPath
        );
        
        return executeFFmpegCommand(command);
    }

    public boolean applyAudioEffect(String inputPath, String outputPath, String effect) {
        String filter;
        switch (effect) {
            case "reverse":
                filter = "areverse";
                break;
            case "fade-in":
                filter = "afade=t=in:st=0:d=2";
                break;
            case "fade-out":
                filter = "afade=t=out:st=-2:d=2";
                break;
            case "echo":
                filter = "aecho=0.8:0.9:500|1000:0.4|0.3";
                break;
            case "reverb":
                filter = "aecho=0.8:0.88:60:0.4";
                break;
            default:
                return false;
        }
        
        String command = String.format(
            "-i \"%s\" -af \"%s\" -c:a pcm_s16le \"%s\"",
            inputPath, filter, outputPath
        );
        
        return executeFFmpegCommand(command);
    }

    public boolean speedUpVideo(String inputPath, String outputPath, float speed) {
        String command = String.format(
            "-i \"%s\" -filter:v \"setpts=%.2f*PTS\" -filter:a \"atempo=%.2f\" -c:v libx264 -c:a aac \"%s\"",
            inputPath, 1.0f / speed, speed, outputPath
        );
        
        return executeFFmpegCommand(command);
    }

    public boolean addTextOverlay(String inputPath, String outputPath, String text, 
                                 String fontColor, int fontSize) {
        String command = String.format(
            "-i \"%s\" -vf \"drawtext=text='%s':fontsize=%d:fontcolor=%s:x=(w-text_w)/2:y=h-th-20\" -c:a copy \"%s\"",
            inputPath, text, fontSize, fontColor, outputPath
        );
        
        return executeFFmpegCommand(command);
    }

    private boolean executeFFmpegCommand(String command) {
        Log.d(TAG, "Executing FFmpeg command: " + command);
        
        FFmpegKitConfig.enableStatisticsCallback(statistics -> {
            Log.d(TAG, "FFmpeg progress: " + statistics.getTime());
        });
        
        FFmpegKit session = FFmpegKit.execute(command);
        
        if (ReturnCode.isSuccess(session.getReturnCode())) {
            Log.d(TAG, "FFmpeg command succeeded");
            return true;
        } else {
            Log.e(TAG, "FFmpeg command failed with return code: " + session.getReturnCode());
            Log.e(TAG, "Error message: " + session.getFailStackTrace());
            return false;
        }
    }

    private String createConcatFile(List<String> paths) {
        try {
            File concatFile = new File(outputDirectory, "concat_" + System.currentTimeMillis() + ".txt");
            
            StringBuilder content = new StringBuilder();
            for (String path : paths) {
                content.append("file '").append(path).append("'\n");
            }
            
            java.io.FileWriter writer = new java.io.FileWriter(concatFile);
            writer.write(content.toString());
            writer.close();
            
            return concatFile.getAbsolutePath();
        } catch (Exception e) {
            Log.e(TAG, "Error creating concat file", e);
            return null;
        }
    }

    private String formatTime(long timeMs) {
        long seconds = (timeMs / 1000) % 60;
        long minutes = (timeMs / (1000 * 60)) % 60;
        long hours = (timeMs / (1000 * 60 * 60));
        
        return String.format("%02d:%02d:%02d.%03d", hours, minutes, seconds, timeMs % 1000);
    }

    public List<String> getSupportedVideoCodecs() {
        List<String> codecs = new ArrayList<>();
        codecs.add("libx264");
        codecs.add("libx265");
        codecs.add("libvpx");
        codecs.add("libvpx-vp9");
        return codecs;
    }

    public List<String> getSupportedAudioCodecs() {
        List<String> codecs = new ArrayList<>();
        codecs.add("aac");
        codecs.add("libmp3lame");
        codecs.add("pcm_s16le");
        codecs.add("vorbis");
        return codecs;
    }
}
