package io.github.abdurazaaqmohammed.ui.viewer;

import android.content.Context;
import android.net.wifi.WifiManager;
import android.util.Log;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.MulticastSocket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Performs bounded SSDP and DNS-SD discovery for local media renderers. */
final class LocalMediaDiscovery {
    private static final String TAG = "LocalMediaDiscovery";
    private static final int MAX_RESULTS = 12;

    private LocalMediaDiscovery() {}

    static List<String> discover(Context context) {
        Map<String, String> devices = new LinkedHashMap<>();
        WifiManager.MulticastLock lock = null;
        try {
            WifiManager wifi = (WifiManager) context.getApplicationContext()
                    .getSystemService(Context.WIFI_SERVICE);
            if (wifi != null) {
                lock = wifi.createMulticastLock(TAG);
                lock.setReferenceCounted(false);
                lock.acquire();
            }
            discoverSsdp(devices);
            discoverGoogleCast(devices);
        } catch (RuntimeException e) {
            Log.w(TAG, "Local device discovery is unavailable", e);
        } finally {
            if (lock != null && lock.isHeld()) lock.release();
        }
        return new ArrayList<>(devices.values());
    }

    private static void discoverSsdp(Map<String, String> devices) {
        byte[] query = ("M-SEARCH * HTTP/1.1\r\n"
                + "HOST: 239.255.255.250:1900\r\n"
                + "MAN: \"ssdp:discover\"\r\n"
                + "MX: 1\r\n"
                + "ST: urn:schemas-upnp-org:device:MediaRenderer:1\r\n\r\n")
                .getBytes(StandardCharsets.US_ASCII);
        try (DatagramSocket socket = new DatagramSocket()) {
            socket.setSoTimeout(250);
            socket.setBroadcast(false);
            InetAddress group = InetAddress.getByName("239.255.255.250");
            socket.send(new DatagramPacket(query, query.length, group, 1900));
            long deadline = System.currentTimeMillis() + 1800;
            byte[] buffer = new byte[2048];
            while (System.currentTimeMillis() < deadline && devices.size() < MAX_RESULTS
                    && !Thread.currentThread().isInterrupted()) {
                DatagramPacket response = new DatagramPacket(buffer, buffer.length);
                try {
                    socket.receive(response);
                } catch (SocketTimeoutException ignored) {
                    continue;
                }
                String body = new String(response.getData(), response.getOffset(),
                        response.getLength(), StandardCharsets.ISO_8859_1);
                String identity = header(body, "ST");
                if (identity == null) identity = header(body, "USN");
                if (identity == null) identity = "UPnP media renderer";
                add(devices, response.getAddress().getHostAddress(), identity);
            }
        } catch (IOException | SecurityException e) {
            Log.i(TAG, "SSDP discovery did not return a result", e);
        }
    }

    private static void discoverGoogleCast(Map<String, String> devices) {
        byte[] query = dnsPtrQuery("_googlecast._tcp.local");
        InetAddress group;
        try {
            group = InetAddress.getByName("224.0.0.251");
        } catch (IOException e) {
            Log.i(TAG, "DNS-SD discovery is unavailable", e);
            return;
        }
        try (MulticastSocket socket = new MulticastSocket(null)) {
            socket.setReuseAddress(true);
            socket.bind(new InetSocketAddress(5353));
            socket.setSoTimeout(250);
            socket.joinGroup(group);
            socket.send(new DatagramPacket(query, query.length, group, 5353));
            long deadline = System.currentTimeMillis() + 1500;
            byte[] buffer = new byte[2048];
            while (System.currentTimeMillis() < deadline && devices.size() < MAX_RESULTS
                    && !Thread.currentThread().isInterrupted()) {
                DatagramPacket response = new DatagramPacket(buffer, buffer.length);
                try {
                    socket.receive(response);
                } catch (SocketTimeoutException ignored) {
                    continue;
                }
                String body = new String(response.getData(), response.getOffset(),
                        response.getLength(), StandardCharsets.ISO_8859_1).toLowerCase(Locale.ROOT);
                if (body.contains("_googlecast") || body.contains("googlecast")) {
                    add(devices, response.getAddress().getHostAddress(), "Google Cast device");
                }
            }
            socket.leaveGroup(group);
        } catch (IOException | SecurityException e) {
            Log.i(TAG, "Google Cast discovery did not return a result", e);
        }
    }

    private static byte[] dnsPtrQuery(String name) {
        byte[] qname = encodeName(name);
        byte[] query = new byte[12 + qname.length + 4];
        query[5] = 1;
        System.arraycopy(qname, 0, query, 12, qname.length);
        int end = 12 + qname.length;
        query[end + 1] = 12;
        query[end + 3] = 1;
        return query;
    }

    private static byte[] encodeName(String name) {
        byte[] raw = name.getBytes(StandardCharsets.US_ASCII);
        java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream(raw.length + 2);
        int start = 0;
        for (int i = 0; i <= raw.length; i++) {
            if (i == raw.length || raw[i] == '.') {
                output.write(i - start);
                output.write(raw, start, i - start);
                start = i + 1;
            }
        }
        output.write(0);
        return output.toByteArray();
    }

    private static String header(String body, String name) {
        for (String line : body.split("\\r?\\n")) {
            int colon = line.indexOf(':');
            if (colon > 0 && name.equalsIgnoreCase(line.substring(0, colon).trim())) {
                String value = line.substring(colon + 1).trim();
                return value.isEmpty() ? null : value;
            }
        }
        return null;
    }

    private static void add(Map<String, String> devices, String address, String name) {
        String key = address + '|' + name;
        if (devices.size() < MAX_RESULTS && !devices.containsKey(key)) {
            devices.put(key, name + " (" + address + ')');
        }
    }
}
