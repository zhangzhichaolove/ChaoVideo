package com.app.chao.chaoapp.playback;

import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;
import androidx.media3.common.text.CueGroup;
import androidx.media3.extractor.text.Subtitle;
import com.app.chao.chaoapp.R;
import okhttp3.Call;
import com.shuyu.gsyvideoplayer.video.NormalGSYVideoPlayer;

/** The original and fullscreen GSY views share one engine; never subscribe per View clone. */
@androidx.annotation.OptIn(markerClass = androidx.media3.common.util.UnstableApi.class)
final class GsySubtitleDisplay {
    private final NormalGSYVideoPlayer root;
    private GsyCueOutput source;
    private CueGroup cues = CueGroup.EMPTY_TIME_ZERO;

    GsySubtitleDisplay(NormalGSYVideoPlayer root) { this.root = root; }

    private final Handler main = new Handler(Looper.getMainLooper());
    private Call request;
    private Subtitle vtt;
    private String requestedId;
    private int event;
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (vtt == null) return;
            long us = root.getCurrentPlayer().getCurrentPositionWhenPlaying() * 1000L;
            int current = vtt.getNextEventTimeIndex(us);
            if (current != event) {
                event = current;
                cues = new CueGroup(vtt.getCues(us), us);
                refresh();
            }
            main.postDelayed(this, 100);
        }
    };

    void useVtt(MovieTracks tracks, String id) {
        if (id.equals(requestedId)) return;
        bind(null);
        requestedId = id;
        request = tracks.captions(id, subtitle -> {
            if (subtitle == null) {
                requestedId = null;
                Toast.makeText(root.getContext(), R.string.caption_error, Toast.LENGTH_SHORT).show();
                return;
            }
            vtt = subtitle;
            event = -2;
            tick.run();
        });
    }

    void bind(GsyCueOutput next) {
        if (request != null) {
            request.cancel();
            request = null;
            requestedId = null;
            main.removeCallbacks(tick);
            vtt = null;
            cues = CueGroup.EMPTY_TIME_ZERO;
        }
        if (source == next) { refresh(); return; }
        if (source != null) source.setListener(null);
        source = next;
        cues = CueGroup.EMPTY_TIME_ZERO;
        refresh();
        if (next != null) next.setListener(group -> {
            if (source != next) return;
            cues = group;
            refresh();
        });
    }

    void refresh() {
        if (root instanceof PlaybackVideoPlayer) ((PlaybackVideoPlayer) root).setSubtitleCues(cues);
        if (root.getCurrentPlayer() instanceof PlaybackVideoPlayer) {
            ((PlaybackVideoPlayer) root.getCurrentPlayer()).setSubtitleCues(cues);
        }
    }
}
