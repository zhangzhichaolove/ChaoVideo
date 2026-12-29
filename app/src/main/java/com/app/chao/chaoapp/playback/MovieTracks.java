package com.app.chao.chaoapp.playback;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;

import androidx.media3.extractor.text.Subtitle;
import androidx.media3.extractor.text.webvtt.WebvttParser;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okio.ByteString;

/** One source and one episode. Only IDs present in this file's catalog may leave the phone. */
@androidx.annotation.OptIn(markerClass = androidx.media3.common.util.UnstableApi.class)
public final class MovieTracks {
    public static final String AUTO = "auto", OFF = "off";
    public static final OkHttpClient CLIENT = new OkHttpClient.Builder()
            .followRedirects(false).callTimeout(15, TimeUnit.SECONDS).build();

    public static final class Track {
        public final String id, language, label;
        public final boolean enabled;

        Track(JSONObject item) throws JSONException {
            long number = item.getLong("id");
            if (number <= 0 || number > 0xffffffffL) throw new JSONException("Invalid track ID");
            id = Long.toString(number);
            language = item.optString("language", "und").toLowerCase(Locale.ROOT);
            enabled = item.optBoolean("enabled");
            String name = item.optString("name");
            if (name.matches("(?i)(Sound|Subtitle|Audio|Text|GPAC .*)Handler")) name = "";
            String lang = chinese(language) ? (language.startsWith("yue") ? "粤语" : "中文")
                    : "und".equals(language) ? "" : Locale.forLanguageTag(language).getDisplayLanguage(Locale.CHINA);
            label = lang.isEmpty() ? name : name.isEmpty() || lang.equals(name) ? lang : lang + " · " + name;
        }
    }

    public final HttpUrl media;
    private final SharedPreferences prefs;
    private final String key;
    public List<Track> audio = Collections.emptyList(), subtitles = Collections.emptyList();
    public boolean switchable;
    public String sound, text;
    private Call pending;

    public MovieTracks(Context context, String base, String url) {
        media = libraryUrl(base, url);
        prefs = context.getSharedPreferences("movie_tracks", Context.MODE_PRIVATE);
        key = ByteString.encodeUtf8(base + "\n" + url).sha256().hex();
        sound = prefs.getString(key + ".a", AUTO);
        text = prefs.getString(key + ".s", AUTO);
    }

    public void select(String audioKey, String textKey) {
        if (sound.equals(audioKey) && text.equals(textKey)) return;
        sound = audioKey;
        text = textKey;
        prefs.edit().putString(key + ".a", sound).putString(key + ".s", text).apply();
    }

    static HttpUrl libraryUrl(String base, String url) {
        if (base == null || url == null) return null;
        HttpUrl api = HttpUrl.parse(base), source = HttpUrl.parse(url);
        if (api == null || source == null || !api.scheme().equals(source.scheme())
                || !api.host().equals(source.host()) || api.port() != source.port()
                || !source.username().isEmpty() || !source.password().isEmpty()) return null;
        String path = Uri.decode(source.encodedPath());
        if (!path.matches("/resources/(video|caowp)/.+\\.(?i:mp4|m4v)")
                || path.contains("\\") || path.contains("/../") || path.indexOf(0) >= 0) return null;
        return source.newBuilder().fragment(null).build();
    }

    public String relativeSource() {
        return media.encodedPath() + (media.encodedQuery() == null ? "" : "?" + media.encodedQuery());
    }

    private HttpUrl endpoint(String name, String id) {
        HttpUrl.Builder builder = media.resolve("/video/" + name).newBuilder()
                .addQueryParameter("src", Uri.decode(media.encodedPath()));
        if (id != null) builder.addQueryParameter("track", id);
        return builder.build();
    }

    /** TV state is untrusted and may refer to native browser tracks, not our MP4 IDs. */
    public void applyRemote(JSONObject state) {
        String audioKey = state.optString("audio", "");
        String textKey = state.optString("subtitle", "");
        if ("0".equals(audioKey)) audioKey = AUTO;
        if (!AUTO.equals(audioKey) && find(audio, audioKey) == null) audioKey = sound;
        if (!AUTO.equals(textKey) && !OFF.equals(textKey) && find(subtitles, textKey) == null) textKey = text;
        select(audioKey, textKey);
    }

    public void load(Runnable ready) {
        if (media == null) return;
        pending = fetch(endpoint("tracks", null), 512 * 1024, bytes -> {
            JSONObject json = new JSONObject(new String(bytes, StandardCharsets.UTF_8));
            List<Track> sounds = parse(json.getJSONArray("audio"));
            List<Track> texts = parse(json.getJSONArray("subtitles"));
            return () -> {
                audio = sounds;
                subtitles = texts;
                switchable = json.optBoolean("switchable");
                ready.run();
            };
        }, ready);
    }

    public void cancel() { if (pending != null) pending.cancel(); }

    static List<Track> parse(JSONArray array) throws JSONException {
        List<Track> result = new ArrayList<>();
        java.util.Set<String> ids = new java.util.HashSet<>();
        for (int i = 0; i < array.length(); i++) {
            Track track = new Track(array.getJSONObject(i));
            if (!ids.add(track.id)) throw new JSONException("Duplicate track");
            result.add(track);
        }
        return result;
    }

    public static Track find(List<Track> list, String id) {
        for (Track track : list) if (track.id.equals(id)) return track;
        return null;
    }

    static boolean chinese(String lang) {
        return lang != null && (lang.startsWith("zh") || lang.startsWith("chi") || lang.startsWith("yue"));
    }

    public static Track preferred(List<Track> list, boolean text) {
        if (text) for (Track track : list) if (chinese(track.language)) return track;
        for (Track track : list) if (track.enabled) return track;
        return list.isEmpty() ? null : list.get(0);
    }

    public long audioId() { return find(audio, sound) != null ? Long.parseLong(sound) : 0; }

    public String subtitleId() {
        return OFF.equals(text) || find(subtitles, text) != null ? text : AUTO;
    }

    public String transportUrl(String original) {
        return switchable && audioId() != 0 ? endpoint("audio.mp4", sound).toString() : original;
    }

    public String captionUrl() {
        Track track = AUTO.equals(text) ? preferred(subtitles, true) : find(subtitles, text);
        return track == null ? null : endpoint("subtitles.vtt", track.id).toString();
    }

    interface Captions { void accept(Subtitle subtitle); }

    Call captions(String id, Captions callback) {
        return fetch(endpoint("subtitles.vtt", id), 16 * 1024 * 1024, bytes -> {
            Subtitle subtitle = new WebvttParser().parseToLegacySubtitle(bytes, 0, bytes.length);
            return () -> callback.accept(subtitle);
        }, () -> callback.accept(null));
    }

    private interface Decode { Runnable read(byte[] data) throws JSONException; }

    private static Call fetch(HttpUrl url, int limit, Decode decode, Runnable failed) {
        Handler main = new Handler(Looper.getMainLooper());
        Call request = CLIENT.newCall(new Request.Builder().url(url).build());
        request.enqueue(new Callback() {
            @Override public void onFailure(Call call, IOException error) { finish(failed); }
            @Override public void onResponse(Call call, Response response) {
                try (Response body = response) {
                    if (!body.isSuccessful() || body.body().source().request(limit + 1L)) {
                        finish(failed);
                        return;
                    }
                    finish(decode.read(body.body().bytes()));
                } catch (IOException | JSONException | RuntimeException e) {
                    finish(failed);
                }
            }
            private void finish(Runnable action) { main.post(() -> { if (!request.isCanceled()) action.run(); }); }
        });
        return request;
    }
}
