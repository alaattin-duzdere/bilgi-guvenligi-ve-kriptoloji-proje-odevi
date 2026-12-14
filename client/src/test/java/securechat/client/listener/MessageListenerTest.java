package securechat.client.listener;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import securechat.client.channel.MessageReceiver;
import securechat.crypto.CommunicationMode;
import securechat.protocol.Message;
import securechat.protocol.MessageType;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Queue;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

@Timeout(5)
class MessageListenerTest {

    private TestMessageReceiver receiver;
    private List<Message> receivedMessages;
    private List<Exception> errors;
    private AtomicInteger disconnectCount;
    private MessageListener listener;

    @BeforeEach
    void setUp() {

        receiver = new TestMessageReceiver();
        receivedMessages = new ArrayList<>();
        errors = new ArrayList<>();
        disconnectCount = new AtomicInteger();

        listener = new MessageListener(
                receiver,
                receivedMessages::add,
                errors::add,
                disconnectCount::incrementAndGet
        );
    }

    @Test
    void shouldHandleIncomingMessages() {

        Message first = createMessage("Merhaba");
        Message second = createMessage("Nasılsın?");

        receiver.messages.add(first);
        receiver.messages.add(second);

        listener.run();

        assertEquals(
                List.of(first, second),
                receivedMessages
        );

        assertTrue(errors.isEmpty());
        assertEquals(1, disconnectCount.get());
    }

    @Test
    void shouldStopWhenConnectionCloses() {

        listener.run();

        assertTrue(receivedMessages.isEmpty());
        assertTrue(errors.isEmpty());
        assertEquals(1, receiver.receiveCount);
        assertEquals(1, disconnectCount.get());
    }

    @Test
    void shouldHandleIOException() {

        IOException failure =
                new IOException("Bağlantı hatası");

        receiver.ioFailure = failure;

        listener.run();

        assertTrue(receivedMessages.isEmpty());
        assertEquals(1, errors.size());
        assertSame(failure, errors.getFirst());
        assertEquals(1, disconnectCount.get());
    }

    @Test
    void shouldHandleRuntimeException() {

        IllegalStateException failure =
                new IllegalStateException("Aktif kanal yok");

        receiver.runtimeFailure = failure;

        listener.run();

        assertTrue(receivedMessages.isEmpty());
        assertEquals(1, errors.size());
        assertSame(failure, errors.getFirst());
        assertEquals(1, disconnectCount.get());
    }

    @Test
    void shouldHandleMessageHandlerFailure() {

        RuntimeException failure =
                new RuntimeException("Mesaj işleme hatası");

        receiver.messages.add(createMessage("Merhaba"));

        MessageListener failingListener =
                new MessageListener(
                        receiver,
                        message -> {
                            throw failure;
                        },
                        errors::add,
                        disconnectCount::incrementAndGet
                );

        failingListener.run();

        assertEquals(1, errors.size());
        assertSame(failure, errors.getFirst());
        assertEquals(1, disconnectCount.get());
    }

    @Test
    void shouldStopWhenInterrupted()
            throws InterruptedException {

        receiver.messages.add(createMessage("Merhaba"));

        MessageListener interruptibleListener =
                new MessageListener(
                        receiver,
                        message -> {
                            receivedMessages.add(message);
                            Thread.currentThread().interrupt();
                        },
                        errors::add,
                        disconnectCount::incrementAndGet
                );

        Thread thread =
                Thread.startVirtualThread(interruptibleListener);

        thread.join(2000);

        assertFalse(thread.isAlive());
        assertEquals(1, receivedMessages.size());
        assertEquals(1, receiver.receiveCount);
        assertTrue(errors.isEmpty());
        assertEquals(1, disconnectCount.get());
    }

    private Message createMessage(String text) {

        return new Message(
                MessageType.TEXT_MESSAGE,
                CommunicationMode.INSECURE,
                "client-1",
                "client-2",
                text.getBytes(StandardCharsets.UTF_8)
        );
    }

    private static final class TestMessageReceiver
            implements MessageReceiver {

        private final Queue<Message> messages =
                new ArrayDeque<>();

        private IOException ioFailure;
        private RuntimeException runtimeFailure;
        private int receiveCount;

        @Override
        public Optional<Message> receive() throws IOException {

            receiveCount++;

            if (ioFailure != null) {
                throw ioFailure;
            }

            if (runtimeFailure != null) {
                throw runtimeFailure;
            }

            return Optional.ofNullable(messages.poll());
        }
    }
}