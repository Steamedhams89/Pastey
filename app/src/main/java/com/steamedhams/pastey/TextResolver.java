package com.steamedhams.pastey;

public final class TextResolver {
    private static final String ACTION_PROCESS_TEXT = "android.intent.action.PROCESS_TEXT";
    private static final String ACTION_SEND = "android.intent.action.SEND";
    private static final String MIME_TEXT_PLAIN = "text/plain";

    private TextResolver() {
    }

    public static String resolve(
            String action,
            String mimeType,
            CharSequence processText,
            CharSequence sharedText
    ) {
        if (!MIME_TEXT_PLAIN.equals(mimeType)) {
            return null;
        }

        CharSequence selected;
        if (ACTION_PROCESS_TEXT.equals(action)) {
            selected = processText;
        } else if (ACTION_SEND.equals(action)) {
            selected = sharedText;
        } else {
            return null;
        }

        if (selected == null) {
            return null;
        }
        String value = selected.toString();
        return value.trim().isEmpty() ? null : value;
    }
}
