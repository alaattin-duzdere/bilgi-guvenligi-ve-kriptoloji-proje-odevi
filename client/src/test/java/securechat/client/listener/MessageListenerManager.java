package securechat.client.listener;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import securechat.client.channel.MessageReceiver;

import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

@Timeout(10)
class MessageListenerManagerTest {

    private MessageListenerManager manager;

    @BeforeEach
    void setUp() {
        manager = new MessageListenerManager();
    }

    @Test
    void shouldInitiallyNotBeRunning() {

        assertFalse(manager.isRunning());
    }

    @Test
    void shouldStartListenerOnVirtualThread()
            throws InterruptedException {

        AtomicReference<Thread> runningThread =
                new AtomicReference<>();

        MessageListener listener = createListener(() -> {

            runningThread.set(Thread.currentThread());

            return Optional.empty();
        });

        manager.start(listener);

        assertTrue(
                manager.awaitTermination(Duration.ofSeconds(3))
        );

        Thread thread = runningThread.get();

        assertNotNull(thread);
        assertTrue(thread.isVirtual());
        assertEquals("message-listener", thread.getName());
        assertNotSame(Thread.currentThread(), thread);
        assertFalse(manager.isRunning());
    }

    @Test
    void shouldReportRunningListener()
            throws InterruptedException {

        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);

        MessageListener listener =
                createBlockingListener(started, release);

        manager.start(listener);

        try {
            assertTrue(started.await(3, TimeUnit.SECONDS));
            assertTrue(manager.isRunning());

        } finally {
            release.countDown();

            manager.requestStop();

            assertTrue(
                    manager.awaitTermination(Duration.ofSeconds(3))
            );
        }

        assertFalse(manager.isRunning());
    }

    @Test
    void shouldRejectSecondListenerWhileRunning()
            throws InterruptedException {

        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);

        MessageListener first =
                createBlockingListener(started, release);

        MessageListener second =
                createListener(Optional::empty);

        manager.start(first);

        try {
            assertTrue(started.await(3, TimeUnit.SECONDS));

            assertThrows(
                    IllegalStateException.class,
                    () -> manager.start(second)
            );

            assertTrue(manager.isRunning());

        } finally {
            release.countDown();

            manager.requestStop();

            assertTrue(
                    manager.awaitTermination(Duration.ofSeconds(3))
            );
        }
    }

    @Test
    void shouldStopListenerWhenRequested()
            throws InterruptedException {

        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);

        AtomicInteger disconnectCount = new AtomicInteger();

        MessageListener listener = new MessageListener(
                () -> {
                    started.countDown();

                    try {
                        release.await();

                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }

                    return Optional.empty();
                },
                message -> {},
                exception -> fail(exception),
                disconnectCount::incrementAndGet
        );

        manager.start(listener);

        try {
            assertTrue(started.await(3, TimeUnit.SECONDS));

            manager.requestStop();

            assertTrue(
                    manager.awaitTermination(Duration.ofSeconds(3))
            );

            assertFalse(manager.isRunning());
            assertEquals(1, disconnectCount.get());

        } finally {
            release.countDown();

            manager.requestStop();

            manager.awaitTermination(Duration.ofSeconds(3));
        }
    }

    @Test
    void shouldAllowRestartAfterTermination()
            throws InterruptedException {

        AtomicInteger executionCount = new AtomicInteger();

        MessageListener first = createListener(() -> {

            executionCount.incrementAndGet();

            return Optional.empty();
        });

        MessageListener second = createListener(() -> {

            executionCount.incrementAndGet();

            return Optional.empty();
        });

        manager.start(first);

        assertTrue(
                manager.awaitTermination(Duration.ofSeconds(3))
        );

        assertFalse(manager.isRunning());

        manager.start(second);

        assertTrue(
                manager.awaitTermination(Duration.ofSeconds(3))
        );

        assertFalse(manager.isRunning());
        assertEquals(2, executionCount.get());
    }

    @Test
    void shouldReturnFalseWhenTerminationTimesOut()
            throws InterruptedException {

        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);

        MessageListener listener =
                createBlockingListener(started, release);

        manager.start(listener);

        try {
            assertTrue(started.await(3, TimeUnit.SECONDS));

            assertFalse(
                    manager.awaitTermination(
                            Duration.ofMillis(100)
                    )
            );

            assertTrue(manager.isRunning());

        } finally {
            release.countDown();

            manager.requestStop();

            assertTrue(
                    manager.awaitTermination(Duration.ofSeconds(3))
            );
        }
    }

    @Test
    void shouldReturnTrueWhenNoListenerExists()
            throws InterruptedException {

        assertTrue(
                manager.awaitTermination(Duration.ofSeconds(3))
        );
    }

    @Test
    void shouldAllowStopWithoutActiveListener() {

        assertDoesNotThrow(manager::requestStop);

        assertFalse(manager.isRunning());
    }

    @Test
    void shouldAllowRepeatedStopRequests()
            throws InterruptedException {

        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);

        manager.start(
                createBlockingListener(started, release)
        );

        try {
            assertTrue(started.await(3, TimeUnit.SECONDS));

            assertDoesNotThrow(manager::requestStop);
            assertDoesNotThrow(manager::requestStop);

            assertTrue(
                    manager.awaitTermination(Duration.ofSeconds(3))
            );

            assertDoesNotThrow(manager::requestStop);

            assertFalse(manager.isRunning());

        } finally {
            release.countDown();

            manager.requestStop();

            manager.awaitTermination(Duration.ofSeconds(3));
        }
    }

    @Test
    void shouldRejectNullListener() {

        assertThrows(
                NullPointerException.class,
                () -> manager.start(null)
        );

        assertFalse(manager.isRunning());
    }

    @Test
    void shouldRejectNullTimeout() {

        assertThrows(
                NullPointerException.class,
                () -> manager.awaitTermination(null)
        );
    }

    @Test
    void shouldRejectNegativeTimeout() {

        assertThrows(
                IllegalArgumentException.class,
                () -> manager.awaitTermination(
                        Duration.ofSeconds(-1)
                )
        );
    }

    @Test
    void shouldRejectWaitingForOwnTermination()
            throws InterruptedException {

        AtomicReference<Throwable> failure =
                new AtomicReference<>();

        MessageListener listener = createListener(() -> {

            try {
                manager.awaitTermination(Duration.ofSeconds(1));

            } catch (Exception e) {
                failure.set(e);
            }

            return Optional.empty();
        });

        manager.start(listener);

        assertTrue(
                manager.awaitTermination(Duration.ofSeconds(3))
        );

        assertInstanceOf(
                IllegalStateException.class,
                failure.get()
        );

        assertFalse(manager.isRunning());
    }

    private MessageListener createListener(
            MessageReceiver receiver
    ) {

        return new MessageListener(
                receiver,
                message -> {},
                exception -> fail(exception),
                () -> {}
        );
    }

    private MessageListener createBlockingListener(
            CountDownLatch started,
            CountDownLatch release
    ) {

        return createListener(() -> {

            started.countDown();

            try {
                release.await();

            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }

            return Optional.empty();
        });
    }
}