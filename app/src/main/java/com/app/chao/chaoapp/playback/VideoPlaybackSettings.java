package com.app.chao.chaoapp.playback;

import android.content.Context;
import android.content.SharedPreferences;

/** Playback preferences shared by the online and offline players. */
public final class VideoPlaybackSettings {
    public static final int FIT = 0;
    public static final int CROP = 1;
    public static final int STRETCH = 2;
    private final SharedPreferences preferences;

    public VideoPlaybackSettings(Context context) {
        preferences = context.getApplicationContext()
                .getSharedPreferences("video_playback_settings", Context.MODE_PRIVATE);
    }

    public float speed() {
        try { return validSpeed(preferences.getFloat("speed", 1f)); }
        catch (ClassCastException error) { return 1f; }
    }

    public void setSpeed(float speed) {
        preferences.edit().putFloat("speed", validSpeed(speed)).apply();
    }

    private static float validSpeed(float speed) {
        return Float.isNaN(speed) || speed < 0.25f || speed > 2f ? 1f : speed;
    }

    static final float[] SIZES = {0.8f, 1f, 1.25f, 1.5f};

    public float subtitleSize() {
        try { return preferences.getFloat("subtitle_size", 1f); }
        catch (ClassCastException error) { return 1f; }
    }

    public void setSubtitleSize(float size) {
        for (float option : SIZES) {
            if (option == size && size != subtitleSize()) preferences.edit().putFloat("subtitle_size", size).apply();
        }
    }

    public int aspect() {
        try { return validAspect(preferences.getInt("aspect", FIT)); }
        catch (ClassCastException error) { return FIT; }
    }

    public void setAspect(int aspect) {
        preferences.edit().putInt("aspect", validAspect(aspect)).apply();
    }

    private static int validAspect(int aspect) {
        return aspect >= FIT && aspect <= STRETCH ? aspect : FIT;
    }
}
