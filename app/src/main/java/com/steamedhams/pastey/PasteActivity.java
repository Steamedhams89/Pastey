package com.steamedhams.pastey;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

@SuppressWarnings("deprecation")
public final class PasteActivity extends Activity implements UploadTask.Listener {
    private static final String PASTE_ENDPOINT = "https://paste.rs/";
    private static final String TEXT_PLAIN = "text/plain";

    private UploadTask task;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setResult(RESULT_CANCELED);

        Object retained = getLastNonConfigurationInstance();
        if (retained instanceof UploadTask) {
            task = (UploadTask) retained;
            task.attach(this);
            return;
        }

        String text = resolveIntentText(getIntent());
        if (text == null) {
            finishWithToast("No plain text selected", Toast.LENGTH_SHORT);
            return;
        }

        final PasteClient client;
        try {
            client = new PasteClient(PASTE_ENDPOINT);
        } catch (Exception error) {
            finishWithToast("Pastey failed — try again", Toast.LENGTH_LONG);
            return;
        }

        task = new UploadTask(text, new UploadTask.UploadOperation() {
            @Override
            public String upload(String selectedText) throws Exception {
                return client.createPaste(selectedText);
            }

            @Override
            public void cancel() {
                client.cancel();
            }
        });
        task.attach(this);
        Toast.makeText(this, "Creating Pastey URL…", Toast.LENGTH_SHORT).show();
        task.start();
    }

    private static String resolveIntentText(Intent intent) {
        if (intent == null) {
            return null;
        }

        String action = intent.getAction();
        String mimeType = intent.getType();
        CharSequence processText = null;
        CharSequence sharedText = null;

        if (Intent.ACTION_PROCESS_TEXT.equals(action) && TEXT_PLAIN.equals(mimeType)) {
            processText = intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT);
        } else if (Intent.ACTION_SEND.equals(action) && TEXT_PLAIN.equals(mimeType)) {
            sharedText = intent.getCharSequenceExtra(Intent.EXTRA_TEXT);
        } else {
            return null;
        }

        return TextResolver.resolve(action, mimeType, processText, sharedText);
    }

    @Override
    public Object onRetainNonConfigurationInstance() {
        return task;
    }

    @Override
    protected void onDestroy() {
        if (task != null) {
            task.detach(this);
            if (!isChangingConfigurations()) {
                task.cancel();
            }
        }
        super.onDestroy();
    }

    @Override
    public void onUploadFinished(UploadTask source) {
        runOnUiThread(() -> deliverResult(source));
    }

    private void deliverResult(UploadTask source) {
        if (task != source || isFinishing() || isDestroyed()) {
            return;
        }

        UploadTask.Result result = source.consume(this);
        if (result == null) {
            return;
        }
        if (result.url == null) {
            finishWithToast(result.error, Toast.LENGTH_LONG);
            return;
        }

        ClipboardManager clipboard = getSystemService(ClipboardManager.class);
        if (clipboard == null) {
            finishWithToast("Paste created, but clipboard is unavailable", Toast.LENGTH_LONG);
            return;
        }
        clipboard.setPrimaryClip(ClipData.newPlainText("Pastey URL", result.url));
        finishWithToast("Pastey URL copied", Toast.LENGTH_SHORT);
    }

    private void finishWithToast(String message, int duration) {
        Toast.makeText(this, message, duration).show();
        finish();
    }
}
