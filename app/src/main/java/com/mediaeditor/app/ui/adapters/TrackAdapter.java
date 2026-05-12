package com.mediaeditor.app.ui.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.SeekBar;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.mediaeditor.app.R;
import com.mediaeditor.app.models.MediaTrack;
import java.util.List;

public class TrackAdapter extends RecyclerView.Adapter<TrackAdapter.TrackViewHolder> {
    private List<MediaTrack> trackList;
    private OnTrackActionListener listener;
    
    public interface OnTrackActionListener {
        void onRemoveTrack(int position);
        void onVolumeChanged(int position, float volume);
    }
    
    public TrackAdapter(List<MediaTrack> trackList, OnTrackActionListener listener) {
        this.trackList = trackList;
        this.listener = listener;
    }
    
    @NonNull
    @Override
    public TrackViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
            .inflate(R.layout.item_track, parent, false);
        return new TrackViewHolder(view);
    }
    
    @Override
    public void onBindViewHolder(@NonNull TrackViewHolder holder, int position) {
        MediaTrack track = trackList.get(position);
        holder.bind(track, position);
    }
    
    @Override
    public int getItemCount() {
        return trackList.size();
    }
    
    class TrackViewHolder extends RecyclerView.ViewHolder {
        private ImageView ivTrackIcon;
        private TextView tvTrackName;
        private TextView tvTrackType;
        private TextView tvTrackDuration;
        private SeekBar seekBarVolume;
        private TextView tvVolumeValue;
        private ImageButton btnRemove;
        
        public TrackViewHolder(@NonNull View itemView) {
            super(itemView);
            
            ivTrackIcon = itemView.findViewById(R.id.iv_track_icon);
            tvTrackName = itemView.findViewById(R.id.tv_track_name);
            tvTrackType = itemView.findViewById(R.id.tv_track_type);
            tvTrackDuration = itemView.findViewById(R.id.tv_track_duration);
            seekBarVolume = itemView.findViewById(R.id.seek_bar_volume);
            tvVolumeValue = itemView.findViewById(R.id.tv_volume_value);
            btnRemove = itemView.findViewById(R.id.btn_remove);
        }
        
        public void bind(MediaTrack track, int position) {
            tvTrackName.setText(track.getName());
            tvTrackType.setText(track.getTypeString());
            tvTrackDuration.setText(track.getFormattedDuration());
            
            if (track.getType() == MediaTrack.TYPE_VIDEO) {
                ivTrackIcon.setImageResource(android.R.drawable.ic_menu_camera);
            } else {
                ivTrackIcon.setImageResource(android.R.drawable.ic_media_play);
            }
            
            seekBarVolume.setMax(100);
            seekBarVolume.setProgress((int)(track.getVolume() * 100));
            tvVolumeValue.setText(String.format("%.0f%%", track.getVolume() * 100));
            
            seekBarVolume.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                    if (fromUser) {
                        float volume = progress / 100.0f;
                        tvVolumeValue.setText(String.format("%.0f%%", volume * 100));
                        if (listener != null) {
                            listener.onVolumeChanged(position, volume);
                        }
                    }
                }
                
                @Override
                public void onStartTrackingTouch(SeekBar seekBar) {}
                
                @Override
                public void onStopTrackingTouch(SeekBar seekBar) {}
            });
            
            btnRemove.setOnClickListener(v -> {
                if (listener != null) {
                    listener.onRemoveTrack(position);
                }
            });
        }
    }
}
