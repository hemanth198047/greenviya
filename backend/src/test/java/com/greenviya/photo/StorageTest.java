package com.greenviya.photo;

import static org.junit.jupiter.api.Assertions.*;

import com.greenviya.common.ApiException;
import java.net.ServerSocket;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class StorageTest {
    private final Map<String, byte[]> disk = new HashMap<>();
    private final FileStorage memory = new FileStorage() {
        public void put(String key, byte[] content) { disk.put(key, content); }
        public byte[] get(String key) { return disk.get(key); }
        public void delete(String key) { disk.remove(key); }
    };

    @Test
    void encryptionRoundTripsAndBindsTheName() {
        var storage = new EncryptedStorage(memory, new byte[32]);
        byte[] plain = "a photograph of a leaf".getBytes();
        storage.put("a.jpg", plain);
        assertFalse(new String(disk.get("a.jpg")).contains("photograph"));
        assertArrayEquals(plain, storage.get("a.jpg"));
        disk.put("b.jpg", disk.get("a.jpg"));
        assertThrows(IllegalStateException.class, () -> storage.get("b.jpg"));
        disk.put("old.jpg", plain);
        assertArrayEquals(plain, storage.get("old.jpg"), "files from before encryption stay readable");
    }

    /** A stand-in that speaks the reply format of clamd; no real scanner is involved. */
    @Test
    void scannerRefusalStopsTheUpload() throws Exception {
        try (var server = new ServerSocket(0)) {
            var clamd = new Thread(() -> {
                try (var socket = server.accept()) {
                    var in = new java.io.DataInputStream(socket.getInputStream());
                    while (in.read() != 0) { /* command */ }
                    for (int n = in.readInt(); n != 0; n = in.readInt()) in.readNBytes(n);
                    socket.getOutputStream().write("stream: Test-Signature FOUND\0".getBytes());
                } catch (Exception ignored) {
                    // the assertion below reports the failure
                }
            });
            clamd.start();
            var storage = new ScannedStorage(memory, "127.0.0.1", server.getLocalPort());
            assertThrows(ApiException.class, () -> storage.put("x.jpg", new byte[] {1, 2, 3}));
            assertTrue(disk.isEmpty());
        }
    }
}
