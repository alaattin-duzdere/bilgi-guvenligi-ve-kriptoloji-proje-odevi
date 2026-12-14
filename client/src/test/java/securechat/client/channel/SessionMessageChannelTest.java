package securechat.client.channel;

import org.junit.jupiter.api.Test;
import securechat.crypto.CommunicationMode;
import securechat.protocol.Message;
import securechat.protocol.MessageType;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class SessionMessageChannelTest {

    @Test
    void shouldSendThroughActiveChannel() throws Exception {

        TestMessageChannel channel = new TestMessageChannel();

        SessionMessageChannel messaging =
                new SessionMessageChannel(() -> channel);

        Message message = createMessage();

        messaging.send(message);

        assertSame(message, channel.sentMessage);
    }

    @Test
    void shouldReceiveFromActiveChannel() throws Exception {

        TestMessageChannel channel = new TestMessageChannel();

        Message message = createMessage();

        channel.incomingMessage = Optional.of(message);

        SessionMessageChannel messaging =
                new SessionMessageChannel(() -> channel);

        assertSame(
                message,
                messaging.receive().orElseThrow()
        );
    }

    @Test
    void shouldReturnEmptyWhenChannelReturnsEmpty()
            throws Exception {

        TestMessageChannel channel = new TestMessageChannel();

        SessionMessageChannel messaging =
                new SessionMessageChannel(() -> channel);

        assertTrue(messaging.receive().isEmpty());
    }

    @Test
    void shouldRejectNullChannelProvider() {

        assertThrows(
                NullPointerException.class,
                () -> new SessionMessageChannel(null)
        );
    }

    @Test
    void shouldRejectNullMessage() {

        TestMessageChannel channel = new TestMessageChannel();

        SessionMessageChannel messaging =
                new SessionMessageChannel(() -> channel);

        assertThrows(
                NullPointerException.class,
                () -> messaging.send(null)
        );

        assertNull(channel.sentMessage);
    }

    @Test
    void shouldRejectSendWhenChannelIsMissing() {

        SessionMessageChannel messaging =
                new SessionMessageChannel(() -> null);

        assertThrows(
                IllegalStateException.class,
                () -> messaging.send(createMessage())
        );
    }

    @Test
    void shouldRejectReceiveWhenChannelIsMissing() {

        SessionMessageChannel messaging =
                new SessionMessageChannel(() -> null);

        assertThrows(
                IllegalStateException.class,
                messaging::receive
        );
    }

    @Test
    void shouldRejectSendWhenChannelIsClosed() {

        TestMessageChannel channel = new TestMessageChannel();

        channel.close();

        SessionMessageChannel messaging =
                new SessionMessageChannel(() -> channel);

        assertThrows(
                IllegalStateException.class,
                () -> messaging.send(createMessage())
        );

        assertNull(channel.sentMessage);
    }

    @Test
    void shouldRejectReceiveWhenChannelIsClosed() {

        TestMessageChannel channel = new TestMessageChannel();

        channel.close();

        SessionMessageChannel messaging =
                new SessionMessageChannel(() -> channel);

        assertThrows(
                IllegalStateException.class,
                messaging::receive
        );
    }

    @Test
    void shouldSendThroughUpdatedChannel() throws Exception {

        TestMessageChannel first = new TestMessageChannel();
        TestMessageChannel second = new TestMessageChannel();

        AtomicReference<MessageChannel> activeChannel =
                new AtomicReference<>(first);

        SessionMessageChannel messaging =
                new SessionMessageChannel(activeChannel::get);

        Message firstMessage = createMessage();

        messaging.send(firstMessage);

        activeChannel.set(second);

        Message secondMessage = createMessage();

        messaging.send(secondMessage);

        assertSame(firstMessage, first.sentMessage);
        assertSame(secondMessage, second.sentMessage);
    }

    @Test
    void shouldReceiveFromUpdatedChannel() throws Exception {

        TestMessageChannel first = new TestMessageChannel();
        TestMessageChannel second = new TestMessageChannel();

        Message firstMessage = createMessage();
        Message secondMessage = createMessage();

        first.incomingMessage = Optional.of(firstMessage);
        second.incomingMessage = Optional.of(secondMessage);

        AtomicReference<MessageChannel> activeChannel =
                new AtomicReference<>(first);

        SessionMessageChannel messaging =
                new SessionMessageChannel(activeChannel::get);

        assertSame(
                firstMessage,
                messaging.receive().orElseThrow()
        );

        activeChannel.set(second);

        assertSame(
                secondMessage,
                messaging.receive().orElseThrow()
        );
    }

    @Test
    void shouldPropagateSendIOException() {

        TestMessageChannel channel = new TestMessageChannel();

        IOException failure = new IOException("Gönderme hatası");

        channel.sendFailure = failure;

        SessionMessageChannel messaging =
                new SessionMessageChannel(() -> channel);

        IOException exception = assertThrows(
                IOException.class,
                () -> messaging.send(createMessage())
        );

        assertSame(failure, exception);
    }

    @Test
    void shouldPropagateReceiveIOException() {

        TestMessageChannel channel = new TestMessageChannel();

        IOException failure = new IOException("Alma hatası");

        channel.receiveFailure = failure;

        SessionMessageChannel messaging =
                new SessionMessageChannel(() -> channel);

        IOException exception = assertThrows(
                IOException.class,
                messaging::receive
        );

        assertSame(failure, exception);
    }

    private Message createMessage() {

        return new Message(
                MessageType.TEXT_MESSAGE,
                CommunicationMode.INSECURE,
                "C1",
                "C2",
                "Merhaba".getBytes(StandardCharsets.UTF_8)
        );
    }

    private static final class TestMessageChannel
            implements MessageChannel {

        private boolean open = true;

        private Message sentMessage;

        private Optional<Message> incomingMessage =
                Optional.empty();

        private IOException sendFailure;
        private IOException receiveFailure;

        @Override
        public void send(Message message) throws IOException {

            if (sendFailure != null) {
                throw sendFailure;
            }

            sentMessage = message;
        }

        @Override
        public Optional<Message> receive() throws IOException {

            if (receiveFailure != null) {
                throw receiveFailure;
            }

            return incomingMessage;
        }

        @Override
        public boolean isOpen() {
            return open;
        }

        @Override
        public void close() {
            open = false;
        }
    }
}