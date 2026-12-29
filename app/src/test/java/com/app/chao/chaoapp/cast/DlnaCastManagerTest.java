package com.app.chao.chaoapp.cast;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertFalse;

import org.junit.Test;

public class DlnaCastManagerTest {
    @Test public void recognizesLocalNetworkDenialsWithoutTreatingTimeoutsAsPermissionErrors() {
        assertTrue(DlnaCastManager.accessDenied(new java.net.SocketException(
                "sendto failed: EPERM (Operation not permitted)")));
        assertTrue(DlnaCastManager.accessDenied(new java.io.IOException(
                new java.net.SocketException("EACCES"))));
        assertTrue(DlnaCastManager.accessDenied(new SecurityException()));
        assertFalse(DlnaCastManager.accessDenied(new java.net.SocketTimeoutException()));
    }

    @Test
    public void sessionMustMatchBothMediaAndAnActiveTransport() {
        DlnaCastManager.PlaybackStatus status = new DlnaCastManager.PlaybackStatus(
                12000, 60000, "PAUSED_PLAYBACK", "https://example.com/a.mp4");
        assertTrue(status.isActive());
        assertFalse(status.isPlaying());
        assertTrue(status.ownsMedia("https://example.com/a.mp4"));
        assertFalse(status.ownsMedia("https://example.com/b.mp4"));
        assertFalse(new DlnaCastManager.PlaybackStatus(0, 0, "STOPPED", "").isActive());
        assertFalse(new DlnaCastManager.PlaybackStatus(0, 0, "PLAYING", "").ownsMedia(""));
    }

    @Test
    public void parsesDlnaTimeWithFractionalSeconds() {
        assertEquals(3_723_500L, DlnaCastManager.parsePosition("01:02:03.500"));
    }

    @Test
    public void invalidOrUnsupportedTimeIsZero() {
        assertEquals(0L, DlnaCastManager.parsePosition("NOT_IMPLEMENTED"));
        assertEquals(0L, DlnaCastManager.parsePosition("bad"));
    }

    @Test public void transportKeepsQueryAndEscapesNestedSubtitleMetadata() throws Exception {
        String url = "http://host/video/audio.mp4?src=abc&track=22";
        String vtt = "http://host/video/subtitles.vtt?src=abc&track=13";
        String args = DlnaCastManager.transportArguments(url, vtt);
        assertTrue(args.contains("abc&amp;track=22</CurrentURI>"));
        assertTrue(args.contains("abc&amp;amp;track=13"));
        assertEquals(url, DlnaCastManager.findXmlValue(args, "CurrentURI"));
        assertTrue(DlnaCastManager.transportArguments(url, null)
                .contains("<CurrentURIMetaData></CurrentURIMetaData>"));
    }
}
