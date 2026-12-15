package securechat.client.listener;

import java.time.Duration;
import java.util.Objects;

public final class MessageListenerManager {

    private Thread listenerThread;

    public synchronized void start(MessageListener listener) {

        Objects.requireNonNull(listener);

        if (isRunning()) {
            throw new IllegalStateException(
                    "Mesaj dinleyicisi zaten çalışıyor"
            );
        }

        listenerThread = Thread.ofVirtual()
                .name("message-listener")
                .unstarted(listener);

        listenerThread.start();
    }

    public synchronized void requestStop() {

        if (listenerThread != null) {
            listenerThread.interrupt();
        }
    }

    public boolean awaitTermination(Duration timeout)
            throws InterruptedException {

        Objects.requireNonNull(timeout);

        if (timeout.isNegative()) {
            throw new IllegalArgumentException(
                    "Bekleme süresi negatif olamaz"
            );
        }

        Thread active;

        synchronized (this) {
            active = listenerThread;
        }

        if (active == null) {
            return true;
        }

        if (active == Thread.currentThread()) {
            throw new IllegalStateException(
                    "Listener kendi sonlanmasını bekleyemez"
            );
        }

        return active.join(timeout);
    }

    public synchronized boolean isRunning() {

        return listenerThread != null
                && listenerThread.isAlive();
    }
}