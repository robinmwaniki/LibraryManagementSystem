package com.example.librarymanagementsystem.service;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class ClamAvDigitalContentScannerTest {

    @Test
    void sendsInstreamChunksAndAcceptsCleanResponse() throws Exception {
        DigitalContentScanner.ScanResult result = scanWithResponse("stream: OK");
        assertTrue(result.clean());
        assertEquals("OK", result.signature());
    }

    @Test
    void returnsVirusSignatureWhenClamAvFindsMalware() throws Exception {
        DigitalContentScanner.ScanResult result = scanWithResponse("stream: Eicar-Test-Signature FOUND");
        assertFalse(result.clean());
        assertEquals("Eicar-Test-Signature", result.signature());
    }

    @Test
    void failsClosedWhenClamAvCannotBeReached() throws Exception {
        int port;
        try (ServerSocket reservation = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))) {
            port = reservation.getLocalPort();
        }
        ClamAvDigitalContentScanner scanner = new ClamAvDigitalContentScanner("127.0.0.1", port, 200);
        assertThrows(IllegalStateException.class, () -> scanner.scan(new byte[]{1, 2, 3}));
    }

    @Test
    void rejectsInvalidScannerConfiguration() {
        assertThrows(IllegalArgumentException.class,
                () -> new ClamAvDigitalContentScanner(" ", 3310, 1000));
        assertThrows(IllegalArgumentException.class,
                () -> new ClamAvDigitalContentScanner("localhost", 0, 1000));
    }

    private DigitalContentScanner.ScanResult scanWithResponse(String response) throws Exception {
        byte[] payload = "sample file bytes for ClamAV".getBytes(StandardCharsets.US_ASCII);
        try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            ExecutorService executor = Executors.newSingleThreadExecutor();
            try {
                Future<?> serverTask = executor.submit(() -> {
                    try (Socket socket = server.accept()) {
                        InputStream input = socket.getInputStream();
                        assertEquals("zINSTREAM", readUntilNull(input));
                        while (true) {
                            int length = readInt(input);
                            if (length == 0) break;
                            assertEquals(length, input.readNBytes(length).length);
                        }
                        OutputStream output = socket.getOutputStream();
                        output.write((response + "\0").getBytes(StandardCharsets.US_ASCII));
                        output.flush();
                    } catch (IOException ex) {
                        throw new IllegalStateException(ex);
                    }
                });

                ClamAvDigitalContentScanner scanner =
                        new ClamAvDigitalContentScanner("127.0.0.1", server.getLocalPort(), 2000);
                DigitalContentScanner.ScanResult result = scanner.scan(payload);
                serverTask.get(2, TimeUnit.SECONDS);
                return result;
            } finally {
                executor.shutdownNow();
            }
        }
    }

    private String readUntilNull(InputStream input) throws IOException {
        StringBuilder value = new StringBuilder();
        int next;
        while ((next = input.read()) != -1 && next != 0) {
            value.append((char) next);
            if (value.length() > 64) throw new IOException("ClamAV command exceeded limit.");
        }
        return value.toString();
    }

    private int readInt(InputStream input) throws IOException {
        byte[] bytes = input.readNBytes(Integer.BYTES);
        if (bytes.length != Integer.BYTES) throw new IOException("ClamAV stream ended unexpectedly.");
        return ByteBuffer.wrap(bytes).getInt();
    }
}
