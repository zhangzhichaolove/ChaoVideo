package com.app.chao.chaoapp.cast;

import static org.junit.Assert.*;

import com.app.chao.chaoapp.playback.MovieTracks;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

@RunWith(org.robolectric.RobolectricTestRunner.class)
@Config(sdk = 28)
public class PairedCastTest {
    @Test public void loadUsesRelativePathSecondsAndWebTypes() throws Exception {
        MovieTracks tracks = new MovieTracks(RuntimeEnvironment.getApplication(), "https://example.org/",
                "https://example.org/resources/video/a%20b.mp4?episode=2#ignore");
        tracks.select("missing", MovieTracks.OFF);
        JSONObject frame = PairedCast.loadMessage(tracks, "片名", 4123, false, 1.5f, 1.25f, 17);
        assertEquals("load", frame.getString("type"));
        assertEquals("/resources/video/a%20b.mp4?episode=2", frame.getString("src"));
        assertEquals(17, frame.getInt("seq"));
        JSONObject data = frame.getJSONObject("data");
        assertFalse(data.getBoolean("playing"));
        assertEquals(4.123, data.getDouble("time"), 0.001);
        assertEquals(1.25, data.getDouble("size"), 0);
        assertEquals(1.5, data.getDouble("rate"), 0);
        assertEquals("off", data.get("subtitle"));
        assertTrue(data.get("audio") instanceof Number);
        assertFalse(PairedCast.supportedRate(1.75f));
        assertTrue(PairedCast.supportedRate(2.5f));
    }
}
