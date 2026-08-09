package com.steamedhams.pastey;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

public final class UploadTaskTest {
    public static void main(String[] args) throws Exception {
        startsOnlyOnceAndDeliversToReattachedListener();
        deliversPublishedCompletionToLateAttachment();
        cancellationSuppressesDelivery();
        System.out.println("UploadTaskTest: 3 passed");
    }

    private static void startsOnlyOnceAndDeliversToReattachedListener() throws Exception {
        AtomicInteger uploads = new AtomicInteger();
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        UploadTask.UploadOperation operation = new UploadTask.UploadOperation() {
            @Override
            public String upload(String text) throws Exception {
                uploads.incrementAndGet();
                entered.countDown();
                require(release.await(5, TimeUnit.SECONDS), "upload release timed out");
                return "https://paste.rs/one";
            }

            @Override
            public void cancel() {
                release.countDown();
            }
        };

        RecordingListener first = new RecordingListener();
        RecordingListener second = new RecordingListener();
        UploadTask task = new UploadTask("hello", operation);
        task.attach(first);
        task.start();
        task.start();
        require(entered.await(5, TimeUnit.SECONDS), "upload did not start");
        task.detach(first);
        task.attach(second);
        release.countDown();

        require(second.called.await(5, TimeUnit.SECONDS), "reattached listener was not called");
        assertEquals(0, first.calls.get(), "detached listener calls");
        assertEquals(1, second.calls.get(), "reattached listener calls");
        assertEquals(1, uploads.get(), "upload count");
        UploadTask.Result result = task.consume(second);
        assertEquals("https://paste.rs/one", result.url, "result URL");
        assertEquals(null, result.error, "result error");
        assertEquals(null, task.consume(second), "result is consumed once");
    }

    private static void deliversPublishedCompletionToLateAttachment() throws Exception {
        RecordingListener completionObserver = new RecordingListener();
        UploadTask task = new UploadTask("hello", new UploadTask.UploadOperation() {
            @Override
            public String upload(String text) {
                return "https://paste.rs/two";
            }

            @Override
            public void cancel() {
            }
        });
        task.attach(completionObserver);
        task.start();
        require(completionObserver.called.await(5, TimeUnit.SECONDS), "completion was not published");
        task.detach(completionObserver);

        RecordingListener lateListener = new RecordingListener();
        task.attach(lateListener);
        require(lateListener.called.await(5, TimeUnit.SECONDS), "late listener was not called");
        assertEquals(1, completionObserver.calls.get(), "completion observer calls");
        assertEquals(1, lateListener.calls.get(), "late listener calls");
        UploadTask.Result result = task.consume(lateListener);
        assertEquals("https://paste.rs/two", result.url, "late result URL");
    }

    private static void cancellationSuppressesDelivery() throws Exception {
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch exited = new CountDownLatch(1);
        AtomicInteger cancels = new AtomicInteger();
        RecordingListener listener = new RecordingListener();

        UploadTask task = new UploadTask("hello", new UploadTask.UploadOperation() {
            @Override
            public String upload(String text) throws Exception {
                entered.countDown();
                try {
                    release.await(5, TimeUnit.SECONDS);
                    return "https://paste.rs/late";
                } finally {
                    exited.countDown();
                }
            }

            @Override
            public void cancel() {
                cancels.incrementAndGet();
                release.countDown();
            }
        });
        task.attach(listener);
        task.start();
        require(entered.await(5, TimeUnit.SECONDS), "cancel test did not start");
        task.cancel();
        require(exited.await(5, TimeUnit.SECONDS), "cancelled upload did not exit");

        assertEquals(1, cancels.get(), "cancel calls");
        assertEquals(0, listener.calls.get(), "callbacks after cancellation");
        assertEquals(null, task.consume(listener), "cancelled result");
    }

    private static final class RecordingListener implements UploadTask.Listener {
        private final AtomicInteger calls = new AtomicInteger();
        private final CountDownLatch called = new CountDownLatch(1);

        @Override
        public void onUploadFinished(UploadTask task) {
            calls.incrementAndGet();
            called.countDown();
        }
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static void assertEquals(Object expected, Object actual, String label) {
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError(label + ": expected <" + expected + "> but was <" + actual + ">");
        }
    }
}
