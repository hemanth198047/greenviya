package com.greenviya.photo;

import com.greenviya.common.ApiException;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import org.springframework.http.HttpStatus;

/** Asks a ClamAV daemon about each file before it is stored. An upload is refused if the scanner is unreachable. */
public class ScannedStorage implements FileStorage {
    private final FileStorage inner;
    private final String host;
    private final int port;

    public ScannedStorage(FileStorage inner, String host, int port) {
        this.inner = inner;
        this.host = host;
        this.port = port;
    }

    @Override
    public void put(String key, byte[] content) {
        String verdict;
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, port), 3000);
            socket.setSoTimeout(15000);
            var out = new DataOutputStream(socket.getOutputStream());
            out.write("zINSTREAM\0".getBytes(StandardCharsets.US_ASCII));
            out.writeInt(content.length);
            out.write(content);
            out.writeInt(0);
            out.flush();
            verdict = new String(socket.getInputStream().readAllBytes(), StandardCharsets.US_ASCII);
        } catch (IOException e) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Files cannot be checked right now. Try again later.");
        }
        if (!verdict.replace("\0", "").trim().endsWith("OK")) throw ApiException.bad("This file was refused by the virus scanner");
        inner.put(key, content);
    }

    @Override
    public byte[] get(String key) { return inner.get(key); }

    @Override
    public void delete(String key) { inner.delete(key); }
}
