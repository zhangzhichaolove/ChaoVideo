package com.app.chao.chaoapp.cast;

import static org.junit.Assert.*;

import org.junit.Test;

public class RendererDiscoveryTest {
    private static final String TYPE = "urn:schemas-upnp-org:device:MediaRenderer:1";

    @Test public void repliesFollowTheCurrentAddressAndPort() {
        for (String host : new String[]{"192.168.1.20", "192.168.1.110"}) {
            String location = "http://" + host + ":9958/tv/description.xml";
            String response = "HTTP/1.1 200 OK\r\nST: " + TYPE + "\r\nLocation: " + location + "\r\n\r\n";
            assertEquals(location, RendererDiscovery.location(response, host));
            assertNull(RendererDiscovery.location(response, "192.168.1.2"));
        }
    }

    @Test public void rendererAdvertisementsWorkEvenWithoutSearchResponses() {
        String host = "192.168.1.20";
        String location = "http://" + host + ":8100/device.xml";
        String notify = "NOTIFY * HTTP/1.1\r\nNT: urn:schemas-upnp-org:service:AVTransport:1\r\n"
                + "NTS: ssdp:alive\r\nLOCATION: " + location + "\r\n\r\n";
        assertEquals(location, RendererDiscovery.location(notify, host));
        assertNull(RendererDiscovery.location(notify.replace("alive", "byebye"), host));
        assertNull(RendererDiscovery.location(notify.replace("AVTransport", "ContentDirectory"), host));
        assertNull(RendererDiscovery.location(notify.replace("http:", "file:"), host));
        assertNull(RendererDiscovery.location(notify.replace(location, "invalid"), host));
        assertNull(RendererDiscovery.location("M-SEARCH * HTTP/1.1\r\n\r\n", host));
    }
}
