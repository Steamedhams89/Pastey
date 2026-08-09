package com.steamedhams.pastey;

import com.sun.net.httpserver.HttpServer;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

public final class PasteClientTest {
    public static void main(String[] args) throws Exception {
        uploadsExactUnicodeTextAndReturnsTrimmedUrl();
        rejectsPartialUploads();
        rejectsUnsafeResponseUrls();
        rejectsSameHostCleartextUrls();
        rejectsUnexpectedHttpsHosts();
        rejectsEmptyResponses();
        rejectsOversizedResponses();
        cancellationBeforeConnectionIsRejected();
        doesNotFollowRedirects();
        System.out.println("PasteClientTest: 9 passed");
    }

    private static void uploadsExactUnicodeTextAndReturnsTrimmedUrl() throws Exception {
        AtomicReference<String> method = new AtomicReference<>();
        AtomicReference<String> contentType = new AtomicReference<>();
        AtomicReference<String> body = new AtomicReference<>();
        HttpServer server = server(201, "  https://127.0.0.1/test-id\n", method, contentType, body);
        try {
            String endpoint = endpoint(server);
            String selected = "  hello 🐖\nsecond line  ";

            String url = new PasteClient(endpoint).createPaste(selected);

            assertEquals("POST", method.get(), "HTTP method");
            assertEquals("text/plain; charset=utf-8", contentType.get(), "content type");
            assertEquals(selected, body.get(), "uploaded text");
            assertEquals("https://127.0.0.1/test-id", url, "returned URL");
        } finally {
            server.stop(0);
        }
    }

    private static void rejectsPartialUploads() throws Exception {
        HttpServer server = server(206, "https://127.0.0.1/truncated", null, null, null);
        try {
            assertThrowsContaining(
                    () -> new PasteClient(endpoint(server)).createPaste("too much"),
                    "206",
                    "partial upload"
            );
        } finally {
            server.stop(0);
        }
    }

    private static void rejectsUnsafeResponseUrls() throws Exception {
        HttpServer server = server(201, "javascript:alert(1)", null, null, null);
        try {
            assertThrowsContaining(
                    () -> new PasteClient(endpoint(server)).createPaste("hello"),
                    "invalid paste URL",
                    "unsafe response URL"
            );
        } finally {
            server.stop(0);
        }
    }

    private static void rejectsSameHostCleartextUrls() throws Exception {
        HttpServer server = server(201, "http://127.0.0.1/not-secure", null, null, null);
        try {
            assertThrowsContaining(
                    () -> new PasteClient(endpoint(server)).createPaste("hello"),
                    "invalid paste URL",
                    "same-host cleartext response URL"
            );
        } finally {
            server.stop(0);
        }
    }

    private static void rejectsUnexpectedHttpsHosts() throws Exception {
        HttpServer server = server(201, "https://evil.example/stolen", null, null, null);
        try {
            assertThrowsContaining(
                    () -> new PasteClient(endpoint(server)).createPaste("hello"),
                    "unexpected paste URL host",
                    "cross-host response URL"
            );
        } finally {
            server.stop(0);
        }
    }

    private static void rejectsEmptyResponses() throws Exception {
        HttpServer server = server(201, "  \n", null, null, null);
        try {
            assertThrowsContaining(
                    () -> new PasteClient(endpoint(server)).createPaste("hello"),
                    "invalid paste URL",
                    "empty response"
            );
        } finally {
            server.stop(0);
        }
    }

    private static void rejectsOversizedResponses() throws Exception {
        String oversized = new String(new char[4_097]).replace('\0', 'a');
        HttpServer server = server(201, oversized, null, null, null);
        try {
            assertThrowsContaining(
                    () -> new PasteClient(endpoint(server)).createPaste("hello"),
                    "too large",
                    "oversized response"
            );
        } finally {
            server.stop(0);
        }
    }

    private static void cancellationBeforeConnectionIsRejected() throws Exception {
        HttpServer server = server(201, "https://127.0.0.1/too-late", null, null, null);
        try {
            PasteClient client = new PasteClient(endpoint(server));
            client.cancel();
            assertThrowsContaining(
                    () -> client.createPaste("hello"),
                    "cancelled",
                    "pre-connection cancellation"
            );
        } finally {
            server.stop(0);
        }
    }

    private static void doesNotFollowRedirects() throws Exception {
        AtomicInteger destinationHits = new AtomicInteger();
        HttpServer destination = HttpServer.create(
                new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        destination.createContext("/", exchange -> {
            destinationHits.incrementAndGet();
            readAll(exchange.getRequestBody());
            byte[] response = "https://127.0.0.1/followed".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(201, response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
        });
        destination.start();

        HttpServer source = HttpServer.create(
                new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        source.createContext("/", exchange -> {
            readAll(exchange.getRequestBody());
            exchange.getResponseHeaders().add("Location", endpoint(destination));
            exchange.sendResponseHeaders(302, -1);
            exchange.close();
        });
        source.start();

        try {
            assertThrowsContaining(
                    () -> new PasteClient(endpoint(source)).createPaste("hello"),
                    "302",
                    "redirect response"
            );
            assertEquals(0, destinationHits.get(), "redirect destination hits");
        } finally {
            source.stop(0);
            destination.stop(0);
        }
    }

    private static String endpoint(HttpServer server) {
        return "http://127.0.0.1:" + server.getAddress().getPort() + "/";
    }

    private static HttpServer server(
            int status,
            String response,
            AtomicReference<String> method,
            AtomicReference<String> contentType,
            AtomicReference<String> body
    ) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            if (method != null) {
                method.set(exchange.getRequestMethod());
            }
            if (contentType != null) {
                contentType.set(exchange.getRequestHeaders().getFirst("Content-Type"));
            }
            if (body != null) {
                body.set(new String(readAll(exchange.getRequestBody()), StandardCharsets.UTF_8));
            } else {
                readAll(exchange.getRequestBody());
            }
            byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
        return server;
    }

    private static byte[] readAll(InputStream input) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[1024];
        int read;
        while ((read = input.read(buffer)) != -1) {
            output.write(buffer, 0, read);
        }
        return output.toByteArray();
    }

    private static void assertThrowsContaining(ThrowingRunnable action, String expected, String label)
            throws Exception {
        try {
            action.run();
            throw new AssertionError(label + ": expected IOException");
        } catch (IOException error) {
            assertTrue(error.getMessage().contains(expected), label + ": " + error.getMessage());
        }
    }

    private static void assertEquals(Object expected, Object actual, String label) {
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError(label + ": expected <" + expected + "> but was <" + actual + ">");
        }
    }

    private static void assertTrue(boolean condition, String label) {
        if (!condition) {
            throw new AssertionError(label);
        }
    }

    private interface ThrowingRunnable {
        void run() throws Exception;
    }
}
