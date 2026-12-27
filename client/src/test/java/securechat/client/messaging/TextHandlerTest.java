package securechat.client.messaging;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import securechat.crypto.CommunicationMode;
import securechat.protocol.Message;
import securechat.protocol.MessageType;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TextHandlerTest {

    private List<ReceivedTextMessage> receivedMessages;
    private TextHandler handler;

    @BeforeEach
    void setUp() {
        receivedMessages = new ArrayList<>();
        handler = new TextHandler(receivedMessages::add);
    }

    @Test
    void shouldHandleTextMessage() {

        Message message = createMessage("Merhaba");

        handler.handle(message);

        assertEquals(1, receivedMessages.size());

        ReceivedTextMessage received =
                receivedMessages.getFirst();

        assertEquals("client-1", received.senderId());
        assertEquals("Emirhan", received.senderName());
        assertEquals("Merhaba", received.text());
        assertEquals(
                message.getTimestamp(),
                received.timestamp()
        );
    }

    @Test
    void shouldDecodeUtf8Text() {

        String text = "  Türkçe: çğıöşü İĞÜÖŞÇ 😀\n";

        handler.handle(createMessage(text));

        assertEquals(1, receivedMessages.size());
        assertEquals(
                text,
                receivedMessages.getFirst().text()
        );
    }

    @Test
    void shouldHandleMultipleMessages() {

        handler.handle(createMessage("Birinci mesaj"));
        handler.handle(createMessage("İkinci mesaj"));

        assertEquals(2, receivedMessages.size());

        assertEquals(
                "Birinci mesaj",
                receivedMessages.get(0).text()
        );

        assertEquals(
                "İkinci mesaj",
                receivedMessages.get(1).text()
        );
    }

    @Test
    void shouldRejectNullMessage() {

        assertThrows(
                NullPointerException.class,
                () -> handler.handle(null)
        );

        assertTrue(receivedMessages.isEmpty());
    }

    @Test
    void shouldRejectInvalidMessageType() {

        Message message = createMessage("Merhaba");
        message.setType(MessageType.ACK);

        assertThrows(
                IllegalArgumentException.class,
                () -> handler.handle(message)
        );

        assertTrue(receivedMessages.isEmpty());
    }

    @Test
    void shouldRejectNullPayload() {

        Message message = createMessage("Merhaba");
        message.setPayload(null);

        assertThrows(
                NullPointerException.class,
                () -> handler.handle(message)
        );

        assertTrue(receivedMessages.isEmpty());
    }

    @Test
    void shouldRejectNullCallback() {

        assertThrows(
                NullPointerException.class,
                () -> new TextHandler(null)
        );
    }

    private Message createMessage(String text) {

        Message message = new Message(
                MessageType.TEXT_MESSAGE,
                CommunicationMode.INSECURE,
                "client-1",
                "client-2",
                text.getBytes(StandardCharsets.UTF_8)
        );

        message.setSenderName("Emirhan");

        return message;
    }
}