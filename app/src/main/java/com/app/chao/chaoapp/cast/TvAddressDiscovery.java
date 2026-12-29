package com.app.chao.chaoapp.cast;

import android.content.Context;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import android.os.Build;

import java.net.InetAddress;
import java.util.ArrayDeque;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Some TVs advertise AirPlay via mDNS but only answer unicast SSDP. Resolve their
 * current addresses for this search only; an AirPlay record is NOT a DLNA device.
 */
@SuppressWarnings("deprecation") // resolveService also works on devices before API 34.
final class TvAddressDiscovery implements AutoCloseable, NsdManager.DiscoveryListener,
        NsdManager.ResolveListener {
    private final NsdManager nsd;
    private final Queue<NsdServiceInfo> pending = new ArrayDeque<>();
    private final Queue<InetAddress> addresses = new ConcurrentLinkedQueue<>();
    private boolean resolving;
    private boolean closed;

    TvAddressDiscovery(Context context) {
        nsd = (NsdManager) context.getSystemService(Context.NSD_SERVICE);
        if (nsd != null) {
            try {
                nsd.discoverServices("_airplay._tcp", NsdManager.PROTOCOL_DNS_SD, this);
            } catch (RuntimeException unavailable) {
                // NSD is optional. Normal SSDP and renderer announcements still work.
                closed = true;
            }
        }
    }

    InetAddress poll() {
        return addresses.poll();
    }

    @Override public synchronized void onServiceFound(NsdServiceInfo service) {
        if (closed || pending.size() >= 24) return;
        pending.add(service);
        if (!resolving) resolveNext();
    }

    // Older Android versions only accept one resolve request at a time.
    private void resolveNext() {
        resolving = false;
        while (!closed && !pending.isEmpty()) {
            try {
                resolving = true;
                nsd.resolveService(pending.remove(), this);
                return;
            } catch (RuntimeException unavailable) {
                resolving = false;
            }
        }
    }

    @Override public synchronized void onServiceResolved(NsdServiceInfo service) {
        if (closed) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            addresses.addAll(service.getHostAddresses());
        } else if (service.getHost() != null) {
            addresses.add(service.getHost());
        }
        resolveNext();
    }

    @Override public synchronized void onResolveFailed(NsdServiceInfo service, int code) {
        resolveNext();
    }

    @Override public void onDiscoveryStarted(String type) {}
    @Override public void onDiscoveryStopped(String type) {}
    @Override public void onServiceLost(NsdServiceInfo service) {}
    @Override public void onStartDiscoveryFailed(String type, int code) {}
    @Override public void onStopDiscoveryFailed(String type, int code) {}

    @Override public synchronized void close() {
        if (closed || nsd == null) return;
        closed = true;
        pending.clear();
        addresses.clear();
        try {
            nsd.stopServiceDiscovery(this);
        } catch (RuntimeException ignored) {
            // Android may already have stopped a failed discovery.
        }
    }
}
