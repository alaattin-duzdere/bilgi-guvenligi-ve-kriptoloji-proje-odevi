package securechat.client.messaging;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import securechat.client.channel.MessageSender;
import securechat.protocol.Message;
import securechat.protocol.MessageType;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TextMessageServiceTest {

    private TestMessageSender sender;
    private TextMessageService service;

    @BeforeEach
    void setUp() {
        sender = new TestMessageSender();
        service = new TextMessageService(sender);
    }

    @Test
    void shouldSendTextMessage() throws Exception {

        service.sendText("client-2", "Merhaba");

        assertEquals(1, sender.sentMessages.size());

        Message message = sender.sentMessages.getFirst();

        assertEquals(MessageType.TEXT_MESSAGE, message.getType());
        assertEquals("client-2", message.getReceiverId());

        assertNull(message.getSenderId());
        assertNull(message.getMode());
        assertNull(message.getIv());
        assertNull(message.getKexMethod());

        assertArrayEquals(
                "Merhaba".getBytes(StandardCharsets.UTF_8),
                message.getPayload()
        );
    }

    @Test
    void shouldEncodeTextAsUtf8() throws Exception {

        String text = "Türkçe: çğıöşü İĞÜÖŞÇ 😀";

        service.sendText("client-2", text);

        Message message = sender.sentMessages.getFirst();

        assertArrayEquals(
                text.getBytes(StandardCharsets.UTF_8),
                message.getPayload()
        );

        assertEquals(
                text,
                new String(
                        message.getPayload(),
                        StandardCharsets.UTF_8
                )
        );
    }

    @Test
    void shouldPreserveTextWhitespace() throws Exception {

        String text = "  Merhaba\nNasılsın?  ";

        service.sendText("client-2", text);

        Message message = sender.sentMessages.getFirst();

        assertEquals(
                text,
                new String(
                        message.getPayload(),
                        StandardCharsets.UTF_8
                )
        );
    }

    @Test
    void shouldSendMultipleMessages() throws Exception {

        service.sendText("client-2", "Birinci mesaj");
        service.sendText("client-3", "İkinci mesaj");

        assertEquals(2, sender.sentMessages.size());

        Message first = sender.sentMessages.get(0);
        Message second = sender.sentMessages.get(1);

        assertNotSame(first, second);

        assertEquals("client-2", first.getReceiverId());
        assertEquals("client-3", second.getReceiverId());

        assertEquals(
                "Birinci mesaj",
                new String(
                        first.getPayload(),
                        StandardCharsets.UTF_8
                )
        );

        assertEquals(
                "İkinci mesaj",
                new String(
                        second.getPayload(),
                        StandardCharsets.UTF_8
                )
        );
    }

    @Test
    void shouldRejectNullSender() {

        assertThrows(
                NullPointerException.class,
                () -> new TextMessageService(null)
        );
    }

    @Test
    void shouldRejectNullReceiverId() {

        assertThrows(
                NullPointerException.class,
                () -> service.sendText(null, "Merhaba")
        );

        assertTrue(sender.sentMessages.isEmpty());
    }

    @Test
    void shouldRejectEmptyReceiverId() {

        assertThrows(
                IllegalArgumentException.class,
                () -> service.sendText("", "Merhaba")
        );

        assertTrue(sender.sentMessages.isEmpty());
    }

    @Test
    void shouldRejectBlankReceiverId() {

        assertThrows(
                IllegalArgumentException.class,
                () -> service.sendText("   ", "Merhaba")
        );

        assertTrue(sender.sentMessages.isEmpty());
    }

    @Test
    void shouldRejectNullText() {

        assertThrows(
                NullPointerException.class,
                () -> service.sendText("client-2", null)
        );

        assertTrue(sender.sentMessages.isEmpty());
    }

    @Test
    void shouldRejectEmptyText() {

        assertThrows(
                IllegalArgumentException.class,
                () -> service.sendText("client-2", "")
        );

        assertTrue(sender.sentMessages.isEmpty());
    }

    @Test
    void shouldRejectBlankText() {

        assertThrows(
                IllegalArgumentException.class,
                () -> service.sendText("client-2", " \t\n ")
        );

        assertTrue(sender.sentMessages.isEmpty());
    }

    @Test
    void shouldPropagateIOException() {

        IOException failure =
                new IOException("Mesaj gönderilemedi");

        sender.sendFailure = failure;

        IOException exception = assertThrows(
                IOException.class,
                () -> service.sendText("client-2", "Merhaba")
        );

        assertSame(failure, exception);
        assertTrue(sender.sentMessages.isEmpty());
    }

    @Test
    void shouldPropagateIllegalStateException() {

        IllegalStateException failure =
                new IllegalStateException("Aktif oturum bulunamadı");

        sender.stateFailure = failure;

        IllegalStateException exception = assertThrows(
                IllegalStateException.class,
                () -> service.sendText("client-2", "Merhaba")
        );

        assertSame(failure, exception);
        assertTrue(sender.sentMessages.isEmpty());
    }

    private static final class TestMessageSender
            implements MessageSender {

        private final List<Message> sentMessages =
                new ArrayList<>();

        private IOException sendFailure;
        private IllegalStateException stateFailure;

        @Override
        public void send(Message message) throws IOException {

            if (sendFailure != null) {
                throw sendFailure;
            }

            if (stateFailure != null) {
                throw stateFailure;
            }

            sentMessages.add(message);
        }
    }
}