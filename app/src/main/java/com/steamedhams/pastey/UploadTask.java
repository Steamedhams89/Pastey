package com.steamedhams.pastey;

final class UploadTask {
    interface UploadOperation {
        String upload(String text) throws Exception;

        void cancel();
    }

    interface Listener {
        void onUploadFinished(UploadTask task);
    }

    static final class Result {
        final String url;
        final String error;

        private Result(String url, String error) {
            this.url = url;
            this.error = error;
        }

        static Result success(String url) {
            return new Result(url, null);
        }

        static Result failure(String error) {
            return new Result(null, error);
        }
    }

    private final String text;
    private final UploadOperation operation;

    private Listener listener;
    private Result result;
    private Thread worker;
    private boolean started;
    private boolean delivered;
    private boolean cancelled;

    UploadTask(String text, UploadOperation operation) {
        this.text = text;
        this.operation = operation;
    }

    void start() {
        Thread thread;
        synchronized (this) {
            if (started || cancelled) {
                return;
            }
            started = true;
            thread = new Thread(this::runUpload, "pastey-upload");
            worker = thread;
        }
        thread.start();
    }

    void attach(Listener newListener) {
        Listener notify;
        synchronized (this) {
            if (cancelled || delivered) {
                return;
            }
            listener = newListener;
            notify = result == null ? null : newListener;
        }
        if (notify != null) {
            notify.onUploadFinished(this);
        }
    }

    synchronized void detach(Listener oldListener) {
        if (listener == oldListener) {
            listener = null;
        }
    }

    synchronized Result consume(Listener consumer) {
        if (cancelled || delivered || result == null || listener != consumer) {
            return null;
        }
        delivered = true;
        listener = null;
        return result;
    }

    void cancel() {
        Thread thread;
        synchronized (this) {
            if (cancelled || delivered) {
                return;
            }
            cancelled = true;
            listener = null;
            thread = worker;
        }
        try {
            operation.cancel();
        } finally {
            if (thread != null) {
                thread.interrupt();
            }
        }
    }

    private void runUpload() {
        Result uploadResult;
        try {
            uploadResult = Result.success(operation.upload(text));
        } catch (Exception error) {
            if (error instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            uploadResult = Result.failure("Pastey failed — try again");
        }
        complete(uploadResult);
    }

    private void complete(Result uploadResult) {
        Listener notify;
        synchronized (this) {
            if (cancelled) {
                return;
            }
            result = uploadResult;
            notify = listener;
        }
        if (notify != null) {
            notify.onUploadFinished(this);
        }
    }
}
