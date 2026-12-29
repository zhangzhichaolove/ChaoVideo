package com.app.chao.chaoapp.playback;

import static org.junit.Assert.*;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import okhttp3.HttpUrl;

@RunWith(org.robolectric.RobolectricTestRunner.class)
@Config(sdk = 28)
public class MovieTracksTest {
    private static final String BASE = "https://example.org:9090/";
    private static final String URL = BASE + "resources/video/电影%20%23%25.mp4?token=abc#fragment";
    private final Context context = RuntimeEnvironment.getApplication();
    private MovieTracks tracks;

    @Before public void setup() throws Exception {
        context.getSharedPreferences("movie_tracks", Context.MODE_PRIVATE).edit().clear().commit();
        tracks = new MovieTracks(context, BASE, URL);
        tracks.switchable = true;
        tracks.audio = MovieTracks.parse(new JSONArray("[{id:7,language:eng,enabled:true},{id:31,language:jpn}]"));
        tracks.subtitles = MovieTracks.parse(new JSONArray("[{id:9,language:eng,enabled:true},{id:48,language:zho}]"));
    }

    @Test public void catalogIsOnlyForSameOriginLibraryMp4() {
        assertNull(MovieTracks.libraryUrl(null, URL));
        assertNull(MovieTracks.libraryUrl("http://example.org:9090/", URL));
        assertNull(MovieTracks.libraryUrl("https://example.org/", URL));
        assertNull(MovieTracks.libraryUrl("https://other.org:9090/", URL));
        assertNull(MovieTracks.libraryUrl(BASE, BASE + "resources/video/a.mkv"));
        assertNull(MovieTracks.libraryUrl(BASE, BASE + "resources/video/a%2f..%2fb.mp4"));
        assertNull(MovieTracks.libraryUrl(BASE, BASE + "resources/music/a.mp4"));
        assertNotNull(MovieTracks.libraryUrl(BASE, BASE + "resources/caowp/show.M4V"));
    }

    @Test public void dlnaUsesRealIdsWithoutDoubleEncodingOrLeakingQuery() {
        assertEquals("48", HttpUrl.get(tracks.captionUrl()).queryParameter("track"));
        tracks.select("31", "9");
        HttpUrl sound = HttpUrl.get(tracks.transportUrl(URL));
        assertEquals("/video/audio.mp4", sound.encodedPath());
        assertEquals("/resources/video/电影 #%.mp4", sound.queryParameter("src"));
        assertEquals("31", sound.queryParameter("track"));
        assertFalse(sound.toString().contains("token"));
        assertEquals("9", HttpUrl.get(tracks.captionUrl()).queryParameter("track"));
        tracks.switchable = false;
        assertEquals(URL, tracks.transportUrl(URL));
    }

    @Test public void recoveryIsPerSourceAndMedia() {
        tracks.select("31", MovieTracks.OFF);
        assertNull(tracks.captionUrl());
        MovieTracks reopened = new MovieTracks(context, BASE, URL);
        assertEquals("31", reopened.sound);
        assertEquals(MovieTracks.OFF, reopened.text);
        assertEquals(MovieTracks.AUTO, new MovieTracks(context, BASE, URL + "2").text);
        assertEquals(MovieTracks.AUTO, new MovieTracks(context, BASE + "second/", URL).sound);
        assertEquals(0, reopened.audioId()); // Not authorized by a fresh catalog yet.
    }

    @Test public void stateCannotInventTrackIdsOrUseLocalIndices() throws Exception {
        tracks.applyRemote(new JSONObject("{audio:31,subtitle:'48'}"));
        tracks.applyRemote(new JSONObject("{audio:1,subtitle:'native-0'}"));
        assertEquals(31, tracks.audioId());
        assertEquals("48", tracks.subtitleId());
        tracks.applyRemote(new JSONObject("{audio:0,subtitle:'off'}"));
        assertEquals(0, tracks.audioId());
        assertNull(tracks.captionUrl());
        tracks.select("1", "2");
        assertEquals(URL, tracks.transportUrl(URL));
        assertEquals(MovieTracks.AUTO, tracks.subtitleId());
    }

    @Test public void rejectsAmbiguousAndOutOfRangeIds() {
        for (String value : new String[]{"[{id:0}]", "[{id:7},{id:7}]", "[{id:4294967296}]"}) {
            assertThrows(JSONException.class, () -> MovieTracks.parse(new JSONArray(value)));
        }
    }
}
