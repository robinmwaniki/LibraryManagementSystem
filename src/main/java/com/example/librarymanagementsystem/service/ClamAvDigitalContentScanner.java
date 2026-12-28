package com.example.librarymanagementsystem.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

@Component
@ConditionalOnProperty(prefix = "library.digital-content.antivirus", name = "enabled", havingValue = "true")
public class ClamAvDigitalContentScanner implements DigitalContentScanner {
    private static final int CHUNK_BYTES = 64 * 1024;
    private static final int MAX_RESPONSE_BYTES = 2048;

    private final String host;
    private final int port;
    private final int timeoutMillis;

    public ClamAvDigitalContentScanner(
            @Value("${library.digital-content.antivirus.host:localhost}") String host,
            @Value("${library.digital-content.antivirus.port:3310}") int port,
            @Value("${library.digital-content.antivirus.timeout-ms:5000}") int timeoutMillis) {
        if (host == null || host.isBlank() || port < 1 || port > 65535 || timeoutMillis < 100) {
            throw new IllegalArgumentException("ClamAV host, port and timeout configuration is invalid.");
        }
        this.host = host.trim();
        this.port = port;
        this.timeoutMillis = timeoutMillis;
    }

    @Override
    public ScanResult scan(byte[] content) {
        if (content == null || content.length == 0) {
            throw new IllegalArgumentException("A non-empty file is required for malware scanning.");
        }
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, port), timeoutMillis);
            socket.setSoTimeout(timeoutMillis);
            try (OutputStream output = socket.getOutputStream()) {
                output.write("zINSTREAM\0".getBytes(StandardCharsets.US_ASCII));
                int offset = 0;
                while (offset < content.length) {
                    int length = Math.min(CHUNK_BYTES, content.length - offset);
                    output.write(ByteBuffer.allocate(Integer.BYTES).putInt(length).array());
                    output.write(content, offset, length);
                    offset += length;
                }
                output.write(new byte[Integer.BYTES]);
                output.flush();
            }
            String response = readResponse(socket.getInputStream());
            if (response.endsWith(" OK")) return new ScanResult(true, "OK");
            if (response.endsWith(" FOUND")) {
                String signature = response.substring(response.indexOf(':') + 1).replace("FOUND", "").trim();
                return new ScanResult(false, signature.isBlank() ? "Malware detected" : signature);
            }
            throw new IOException("ClamAV returned an unexpected response.");
        } catch (IOException ex) {
            throw new IllegalStateException("Antivirus scanning is unavailable; the upload was blocked.", ex);
        }
    }

    private String readResponse(InputStream input) throws IOException {
        ByteArrayOutputStream response = new ByteArrayOutputStream();
        int value;
        while ((value = input.read()) != -1) {
            if (value == 0 || value == '\n') break;
            if (response.size() >= MAX_RESPONSE_BYTES) {
                throw new IOException("ClamAV response exceeded the permitted length.");
            }
            response.write(value);
        }
        if (response.size() == 0) throw new IOException("ClamAV returned an empty response.");
        return response.toString(StandardCharsets.US_ASCII).trim();
    }
}
