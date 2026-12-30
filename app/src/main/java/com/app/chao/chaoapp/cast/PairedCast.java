package com.app.chao.chaoapp.cast;

import android.os.Handler;
import android.os.Looper;

import com.app.chao.chaoapp.playback.MovieTracks;

import org.json.JSONException;
import org.json.JSONObject;

import okhttp3.Request;
import okhttp3.Response;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;

/** Phone side of /video/cast. All callbacks, including timeout and disconnect, run on main. */
public final class PairedCast extends WebSocketListener {
    public interface Listener {
        void onPaired();
        void onState(JSONObject state);
        void onDisconnected();
    }

    private final Handler main = new Handler(Looper.getMainLooper());
    private Listener listener;
    private WebSocket socket;
    private boolean paired;
    private final Runnable timeout = this::disconnect;
    private int sequence;

    public void connect(MovieTracks tracks, String code, Listener listener) {
        this.listener = listener;
        socket = MovieTracks.CLIENT.newWebSocket(new Request.Builder()
                .url(tracks.media.resolve("/video/cast")).build(), this);
        // OkHttp queues the first frame until the HTTP upgrade succeeds.
        send(json("role", "phone", "code", code));
        main.postDelayed(timeout, 8000);
    }

    public static final float[] RATES = {0.5f, 0.75f, 1, 1.25f, 1.5f, 2, 2.5f, 3};

    public static boolean supportedRate(float rate) {
        for (float allowed : RATES) if (allowed == rate) return true;
        return false;
    }

    public void load(MovieTracks tracks, String title, long timeMs, boolean playing, float rate, float size) {
        send(loadMessage(tracks, title, timeMs, playing, rate, size, ++sequence));
    }

    static JSONObject loadMessage(MovieTracks tracks, String title, long timeMs, boolean playing,
                                  float rate, float size, int sequence) {
        JSONObject state = json("playing", playing, "time", timeMs / 1000d, "audio", tracks.audioId(),
                "subtitle", tracks.subtitleId(), "size", size, "rate", supportedRate(rate) ? rate : 1);
        return json("type", "load", "seq", sequence, "src", tracks.relativeSource(), "title", title, "data", state);
    }

    public void control(String field, Object value) {
        send(json("type", "control", "seq", ++sequence, "data", json(field, value)));
    }

    private static JSONObject json(Object... pairs) {
        JSONObject object = new JSONObject();
        try {
            for (int i = 0; i < pairs.length; i += 2) object.put((String) pairs[i], pairs[i + 1]);
        } catch (JSONException error) { throw new IllegalArgumentException(error); }
        return object;
    }

    private void send(JSONObject message) {
        if (socket == null) return;
        if (!socket.send(message.toString())) main.post(timeout);
        else if (paired) expectState();
    }

    private void expectState() {
        main.removeCallbacks(timeout);
        main.postDelayed(timeout, 15000);
    }

    @Override public void onMessage(WebSocket ws, String message) {
        main.post(() -> {
            if (socket != ws) return;
            try {
                JSONObject frame = new JSONObject(message);
                switch (frame.getString("type")) {
                    case "paired":
                        if (!paired) {
                            paired = true;
                            main.removeCallbacksAndMessages(null);
                            listener.onPaired();
                        }
                        break;
                    case "state":
                        // Ignore in-flight snapshots from an older episode or command.
                        // Older /tv deployments report no sequence at all.
                        if (paired && sequence > 0 && frame.optInt("seq", sequence) == sequence) {
                            expectState();
                            listener.onState(frame.getJSONObject("data"));
                        }
                        break;
                    case "invalid":
                        disconnect();
                        break;
                }
            } catch (JSONException error) { disconnect(); }
        });
    }

    @Override public void onClosing(WebSocket ws, int code, String reason) { main.post(this::disconnect); }
    @Override public void onFailure(WebSocket ws, Throwable error, Response response) { main.post(this::disconnect); }

    private void disconnect() {
        if (socket == null) return;
        close();
        listener.onDisconnected();
    }

    /** Explicit user action, unlike Activity teardown or a socket timeout. */
    public void stop() {
        if (paired && socket != null) control("stop", true);
        close();
    }

    public void close() {
        main.removeCallbacksAndMessages(null);
        if (socket != null) socket.close(1000, null);
        socket = null;
    }
}
