package com.steamedhams.pastey;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.charset.StandardCharsets;

public final class PasteClient {
    private static final int CONNECT_TIMEOUT_MS = 15_000;
    private static final int READ_TIMEOUT_MS = 15_000;
    private static final int MAX_RESPONSE_BYTES = 4_096;

    private final URL endpoint;
    private final Object connectionLock = new Object();
    private HttpURLConnection activeConnection;
    private boolean cancelled;

    public PasteClient(String endpoint) throws IOException {
        try {
            URL parsed = new URI(endpoint).toURL();
            String protocol = parsed.getProtocol();
            if (!("https".equalsIgnoreCase(protocol) || "http".equalsIgnoreCase(protocol))
                    || parsed.getHost().isEmpty()) {
                throw new IOException("Invalid paste service endpoint");
            }
            this.endpoint = parsed;
        } catch (URISyntaxException | IllegalArgumentException error) {
            throw new IOException("Invalid paste service endpoint", error);
        }
    }

    public String createPaste(String text) throws IOException {
        byte[] payload = text.getBytes(StandardCharsets.UTF_8);
        HttpURLConnection connection = (HttpURLConnection) endpoint.openConnection();
        try {
            register(connection);
            connection.setRequestMethod("POST");
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
            connection.setReadTimeout(READ_TIMEOUT_MS);
            connection.setDoOutput(true);
            connection.setFixedLengthStreamingMode(payload.length);
            connection.setRequestProperty("Content-Type", "text/plain; charset=utf-8");
            connection.setRequestProperty("User-Agent", "Pastey-Android/1.0");

            ensureNotCancelled();
            try (OutputStream output = connection.getOutputStream()) {
                output.write(payload);
            }

            ensureNotCancelled();
            int status = connection.getResponseCode();
            if (status != HttpURLConnection.HTTP_CREATED) {
                throw new IOException("Paste service returned HTTP " + status);
            }

            String result;
            try (InputStream input = connection.getInputStream()) {
                result = new String(readLimited(input), StandardCharsets.UTF_8).trim();
            }
            ensureNotCancelled();
            validatePasteUrl(result);
            return result;
        } finally {
            clear(connection);
            connection.disconnect();
        }
    }

    public void cancel() {
        HttpURLConnection connection;
        synchronized (connectionLock) {
            cancelled = true;
            connection = activeConnection;
        }
        if (connection != null) {
            connection.disconnect();
        }
    }

    private void register(HttpURLConnection connection) throws InterruptedIOException {
        synchronized (connectionLock) {
            if (cancelled) {
                throw new InterruptedIOException("Paste upload cancelled");
            }
            activeConnection = connection;
        }
    }

    private void ensureNotCancelled() throws InterruptedIOException {
        synchronized (connectionLock) {
            if (cancelled) {
                throw new InterruptedIOException("Paste upload cancelled");
            }
        }
    }

    private void clear(HttpURLConnection connection) {
        synchronized (connectionLock) {
            if (activeConnection == connection) {
                activeConnection = null;
            }
        }
    }

    private static byte[] readLimited(InputStream input) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[512];
        int read;
        while ((read = input.read(buffer)) != -1) {
            if (output.size() + read > MAX_RESPONSE_BYTES) {
                throw new IOException("Paste service response was too large");
            }
            output.write(buffer, 0, read);
        }
        return output.toByteArray();
    }

    private void validatePasteUrl(String value) throws IOException {
        try {
            URI uri = new URI(value);
            if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null) {
                throw new IOException("Paste service returned an invalid paste URL");
            }
            if (!endpoint.getHost().equalsIgnoreCase(uri.getHost())) {
                throw new IOException("Paste service returned an unexpected paste URL host");
            }
        } catch (URISyntaxException error) {
            throw new IOException("Paste service returned an invalid paste URL", error);
        }
    }
}
