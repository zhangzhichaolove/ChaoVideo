package com.app.chao.chaoapp.cast;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.MulticastSocket;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** A short-lived DLNA search. The calling thread owns both sockets. */
final class RendererDiscovery implements AutoCloseable {
    private static final String GROUP = "239.255.255.250";
    private static final int PORT = 1900;
    private static final String RENDERER = "urn:schemas-upnp-org:device:MediaRenderer:1";
    private static final String TRANSPORT = "urn:schemas-upnp-org:service:AVTransport:1";
    private final DatagramSocket replies;
    private final MulticastSocket announcements;
    private final Set<InetAddress> queried = new HashSet<>();
    private final byte[] buffer = new byte[8192];

    RendererDiscovery() throws IOException {
        replies = new DatagramSocket();
        try {
            replies.setSoTimeout(140);
            InetAddress group = InetAddress.getByName(GROUP);
            send(group, RENDERER);
            send(group, TRANSPORT);
            send(group, "ssdp:all");
            announcements = listen(group);
        } catch (IOException | RuntimeException error) {
            replies.close();
            throw error;
        }
    }

    @SuppressWarnings("deprecation")
    private static MulticastSocket listen(InetAddress group) {
        MulticastSocket socket = null;
        try {
            socket = new MulticastSocket(null);
            socket.setReuseAddress(true);
            socket.bind(new InetSocketAddress(PORT));
            socket.joinGroup(group);
            socket.setSoTimeout(30);
            return socket;
        } catch (IOException | RuntimeException unavailable) {
            if (socket != null) socket.close();
            return null; // Some phones reserve port 1900; replies still arrive on the ephemeral port.
        }
    }

    void query(InetAddress candidate) {
        if (!(candidate instanceof Inet4Address) || !candidate.isSiteLocalAddress()
                || queried.size() >= 24 || !queried.add(candidate)) return;
        try {
            send(candidate, RENDERER);
            send(candidate, TRANSPORT);
        } catch (IOException ignored) {
            // A stale mDNS advertisement must not interrupt discovery on the current network.
        }
    }

    private void send(InetAddress destination, String target) throws IOException {
        String request = "M-SEARCH * HTTP/1.1\r\n"
                + "HOST: " + destination.getHostAddress() + ":" + PORT + "\r\n"
                + "MAN: \"ssdp:discover\"\r\n"
                + "MX: 2\r\n"
                + "ST: " + target + "\r\n\r\n";
        byte[] data = request.getBytes(StandardCharsets.US_ASCII);
        replies.send(new DatagramPacket(data, data.length, destination, PORT));
    }

    String nextLocation() throws IOException {
        String location = receive(replies);
        if (location != null || announcements == null) return location;
        return receive(announcements);
    }

    private String receive(DatagramSocket socket) throws IOException {
        DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
        try {
            socket.receive(packet);
        } catch (SocketTimeoutException timeout) {
            return null;
        }
        return location(new String(buffer, 0, packet.getLength(), StandardCharsets.UTF_8),
                packet.getAddress().getHostAddress());
    }

    static String location(String message, String sender) {
        boolean notify = message.startsWith("NOTIFY ");
        if (notify) {
            if (!"ssdp:alive".equalsIgnoreCase(header(message, "NTS"))) return null;
        } else if (!message.startsWith("HTTP/1.1 200") && !message.startsWith("HTTP/1.0 200")) {
            return null;
        }
        String type = header(message, notify ? "NT" : "ST").toLowerCase(Locale.ROOT);
        if (!type.contains(":device:mediarenderer:") && !type.contains(":service:avtransport:")
                && !type.equals("upnp:rootdevice") && !type.equals("ssdp:all") && !type.isEmpty()) return null;
        String location = header(message, "LOCATION");
        try {
            URL url = new URL(location);
            if (!"http".equals(url.getProtocol()) && !"https".equals(url.getProtocol())) return null;
            // Never let an unsolicited announcement direct an HTTP request at another host.
            if (url.getUserInfo() != null || !sender.equals(url.getHost())) return null;
            return location;
        } catch (IOException malformed) {
            return null;
        }
    }

    private static String header(String message, String name) {
        for (String line : message.split("\n")) {
            int split = line.indexOf(':');
            if (split > 0 && name.equalsIgnoreCase(line.substring(0, split).trim())) {
                return line.substring(split + 1).trim();
            }
        }
        return "";
    }

    @Override public void close() {
        if (announcements != null) announcements.close();
        replies.close();
    }
}
