package com.mediaeditor.app.ui.activities;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.mediaeditor.app.R;
import com.mediaeditor.app.ui.fragments.*;
import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {
    private static final int REQUEST_PERMISSIONS = 100;
    private static final int PICK_MEDIA_REQUEST = 101;
    
    private BottomNavigationView bottomNavigation;
    private Uri selectedMediaUri;
    private String currentMediaPath;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        
        bottomNavigation = findViewById(R.id.bottom_navigation);
        setupBottomNavigation();
        
        if (savedInstanceState == null) {
            loadFragment(new VideoEditorFragment());
        }
        
        checkPermissions();
    }

    private void setupBottomNavigation() {
        bottomNavigation.setOnItemSelectedListener(item -> {
            Fragment fragment = null;
            int itemId = item.getItemId();
            
            if (itemId == R.id.nav_video_editor) {
                fragment = new VideoEditorFragment();
            } else if (itemId == R.id.nav_audio_editor) {
                fragment = new AudioEditorFragment();
            } else if (itemId == R.id.nav_speech_recognition) {
                fragment = new SpeechRecognitionFragment();
            } else if (itemId == R.id.nav_multi_merge) {
                fragment = new MultiMergeFragment();
            }
            
            if (fragment != null) {
                loadFragment(fragment);
                return true;
            }
            return false;
        });
    }

    private void loadFragment(Fragment fragment) {
        getSupportFragmentManager()
            .beginTransaction()
            .replace(R.id.fragment_container, fragment)
            .commit();
    }

    private void checkPermissions() {
        String[] permissions = {
            Manifest.permission.READ_EXTERNAL_STORAGE,
            Manifest.permission.WRITE_EXTERNAL_STORAGE,
            Manifest.permission.RECORD_AUDIO
        };
        
        boolean allGranted = true;
        for (String permission : permissions) {
            if (ContextCompat.checkSelfPermission(this, permission) 
                != PackageManager.PERMISSION_GRANTED) {
                allGranted = false;
                break;
            }
        }
        
        if (!allGranted) {
            ActivityCompat.requestPermissions(this, permissions, REQUEST_PERMISSIONS);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, 
                                         @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        
        if (requestCode == REQUEST_PERMISSIONS) {
            boolean allGranted = true;
            for (int result : grantResults) {
                if (result != PackageManager.PERMISSION_GRANTED) {
                    allGranted = false;
                    break;
                }
            }
            
            if (!allGranted) {
                Toast.makeText(this, R.string.permission_denied, Toast.LENGTH_LONG).show();
            }
        }
    }

    public void openMediaPicker() {
        Intent intent = new Intent(Intent.ACTION_PICK, MediaStore.Audio.Media.EXTERNAL_CONTENT_URI);
        intent.setType("video/* audio/*");
        startActivityForResult(Intent.createChooser(intent, getString(R.string.select_media)), 
                             PICK_MEDIA_REQUEST);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        
        if (requestCode == PICK_MEDIA_REQUEST && resultCode == RESULT_OK && data != null) {
            selectedMediaUri = data.getData();
            if (selectedMediaUri != null) {
                currentMediaPath = getPathFromUri(selectedMediaUri);
                notifyMediaSelected(currentMediaPath);
            }
        }
    }

    private String getPathFromUri(Uri uri) {
        String path = null;
        String[] projection = {MediaStore.MediaColumns.DATA};
        
        try {
            android.database.Cursor cursor = getContentResolver().query(uri, projection, 
                null, null, null);
            if (cursor != null && cursor.moveToFirst()) {
                int columnIndex = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATA);
                path = cursor.getString(columnIndex);
                cursor.close();
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        
        if (path == null) {
            path = uri.getPath();
        }
        
        return path;
    }

    private void notifyMediaSelected(String path) {
        Fragment currentFragment = getSupportFragmentManager()
            .findFragmentById(R.id.fragment_container);
        
        if (currentFragment instanceof MediaSelectionListener) {
            ((MediaSelectionListener) currentFragment).onMediaSelected(path);
        }
    }

    public String getOutputDirectory() {
        File mediaDir = getExternalFilesDir(Environment.DIRECTORY_MOVIES);
        File outputDir = new File(mediaDir, "MediaEditor");
        if (!outputDir.exists()) {
            outputDir.mkdirs();
        }
        return outputDir.getAbsolutePath();
    }

    public String generateOutputFileName(String prefix, String extension) {
        String timestamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
        return prefix + "_" + timestamp + "." + extension;
    }

    public interface MediaSelectionListener {
        void onMediaSelected(String path);
    }

    public Uri getSelectedMediaUri() {
        return selectedMediaUri;
    }

    public String getCurrentMediaPath() {
        return currentMediaPath;
    }
}
