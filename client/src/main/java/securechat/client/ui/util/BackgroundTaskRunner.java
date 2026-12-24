package securechat.client.ui.util;

import javafx.application.Platform;
import javafx.concurrent.Task;

import java.util.concurrent.Callable;
import java.util.function.Consumer;

public final class BackgroundTaskRunner {

    private volatile boolean closed;

    public <T> void run(
            Callable<T> work,
            Consumer<T> success,
            Consumer<Throwable> failure
    ) {
        if (closed) {
            return;
        }

        Task<T> task = new Task<>() {
            @Override
            protected T call() throws Exception {
                return work.call();
            }
        };

        task.setOnSucceeded(event -> {
            if (!closed) {
                success.accept(task.getValue());
            }
        });

        task.setOnFailed(event -> {
            if (!closed) {
                failure.accept(task.getException());
            }
        });

        Thread.ofPlatform().daemon(true).start(task);
    }

    public void runOnUi(Runnable action) {
        Platform.runLater(() -> {
            if (!closed) {
                action.run();
            }
        });
    }

    public void close() {
        closed = true;
    }
}