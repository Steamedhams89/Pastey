package com.steamedhams.pastey;

public final class TextResolverTest {
    private static final String PROCESS_TEXT = "android.intent.action.PROCESS_TEXT";
    private static final String SEND = "android.intent.action.SEND";

    public static void main(String[] args) {
        processTextUsesOnlyProcessExtraWithoutTrimming();
        sharedTextUsesOnlyShareExtra();
        whitespaceOnlyTextIsRejected();
        hostileActionsAreRejected();
        nonPlainTextIsRejected();
        System.out.println("TextResolverTest: 5 passed");
    }

    private static void processTextUsesOnlyProcessExtraWithoutTrimming() {
        String actual = TextResolver.resolve(
                PROCESS_TEXT, "text/plain", "  selected 🐖  ", "wrong");
        assertEquals("  selected 🐖  ", actual, "process text");
    }

    private static void sharedTextUsesOnlyShareExtra() {
        String actual = TextResolver.resolve(SEND, "text/plain", "wrong", "shared text");
        assertEquals("shared text", actual, "shared text");
    }

    private static void whitespaceOnlyTextIsRejected() {
        assertEquals(null,
                TextResolver.resolve(PROCESS_TEXT, "text/plain", " \n\t ", "wrong"),
                "blank process text");
        assertEquals(null,
                TextResolver.resolve(SEND, "text/plain", "wrong", null),
                "missing shared text");
    }

    private static void hostileActionsAreRejected() {
        assertEquals(null,
                TextResolver.resolve("evil.explicit.ACTION", "text/plain", "secret", "secret"),
                "explicit hostile action");
        assertEquals(null,
                TextResolver.resolve(null, "text/plain", "secret", "secret"),
                "missing action");
    }

    private static void nonPlainTextIsRejected() {
        assertEquals(null,
                TextResolver.resolve(PROCESS_TEXT, null, "secret", null),
                "missing MIME type");
        assertEquals(null,
                TextResolver.resolve(SEND, "text/html", null, "<b>secret</b>"),
                "wrong MIME type");
    }

    private static void assertEquals(Object expected, Object actual, String label) {
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError(label + ": expected <" + expected + "> but was <" + actual + ">");
        }
    }
}
