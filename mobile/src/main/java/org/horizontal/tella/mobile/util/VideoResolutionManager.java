package org.horizontal.tella.mobile.util;

import androidx.annotation.NonNull;
import androidx.camera.video.FallbackStrategy;
import androidx.camera.video.Quality;
import androidx.camera.video.QualitySelector;

import org.horizontal.tella.mobile.R;
import org.horizontal.tella.mobile.data.sharedpref.Preferences;
import org.horizontal.tella.mobile.presentation.entity.VideoResolutionOption;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;

public class VideoResolutionManager {
    private static final String HIGHEST_KEY = "highest";

    private final HashMap<String, VideoResolutionOption> options;

    public VideoResolutionManager(@NonNull List<Quality> supportedQualities) {
        options = new LinkedHashMap<>();
        options.put(HIGHEST_KEY, new VideoResolutionOption(
                HIGHEST_KEY,
                buildHighestSelector(supportedQualities),
                R.string.camera_video_resolution_select_highest,
                highestDetail(supportedQualities),
                R.string.camera_resolution_highest_feedback
        ));
        if (supportedQualities.contains(Quality.FHD)) {
            options.put("high", new VideoResolutionOption(
                    "high",
                    QualitySelector.from(Quality.FHD),
                    R.string.camera_video_resolution_select_1080p,
                    "1080p",
                    R.string.camera_resolution_high_feedback
            ));
        }
        if (supportedQualities.contains(Quality.HD)) {
            options.put("medium", new VideoResolutionOption(
                    "medium",
                    QualitySelector.from(Quality.HD),
                    R.string.camera_video_resolution_select_720p,
                    "720p",
                    R.string.camera_resolution_medium_feedback
            ));
        }
        if (supportedQualities.contains(Quality.SD)) {
            options.put("low", new VideoResolutionOption(
                    "low",
                    QualitySelector.from(Quality.SD),
                    R.string.camera_video_resolution_select_480p,
                    "480p",
                    R.string.camera_resolution_low_feedback
            ));
        }
    }

    @NonNull
    public QualitySelector getQualitySelector() {
        return options.get(getVideoQualityOptionKey()).getQualitySelector();
    }

    @NonNull
    public ArrayList<VideoResolutionOption> getOptionsList() {
        return new ArrayList<>(options.values());
    }

    @NonNull
    public String getVideoQualityOptionKey() {
        String saved = Preferences.getVideoResolution();
        return saved != null && options.containsKey(saved) ? saved : HIGHEST_KEY;
    }

    public void putVideoQualityOption(@NonNull String key) {
        Preferences.setVideoResolution(key);
    }

    @NonNull
    private static String highestDetail(@NonNull List<Quality> supportedQualities) {
        if (supportedQualities.contains(Quality.UHD)) return "4K";
        if (supportedQualities.contains(Quality.FHD)) return "1080p";
        if (supportedQualities.contains(Quality.HD)) return "720p";
        return "480p";
    }

    @NonNull
    private static QualitySelector buildHighestSelector(@NonNull List<Quality> supportedQualities) {
        List<Quality> preferenceOrder = Arrays.asList(Quality.UHD, Quality.FHD, Quality.HD, Quality.SD);
        List<Quality> ordered = new ArrayList<>();
        for (Quality quality : preferenceOrder) {
            if (supportedQualities.contains(quality)) {
                ordered.add(quality);
            }
        }
        if (ordered.isEmpty()) {
            return QualitySelector.from(Quality.SD);
        }
        return QualitySelector.fromOrderedList(
                ordered,
                FallbackStrategy.lowerQualityOrHigherThan(Quality.SD)
        );
    }
}
