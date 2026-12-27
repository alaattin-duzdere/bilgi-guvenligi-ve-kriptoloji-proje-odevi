package securechat.client.messaging;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import securechat.crypto.CommunicationMode;
import securechat.protocol.Message;
import securechat.protocol.MessageType;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class AckHandlerTest {

    private List<ReceivedAck> receivedAcks;
    private AckHandler handler;

    @BeforeEach
    void setUp() {
        receivedAcks = new ArrayList<>();
        handler = new AckHandler(receivedAcks::add);
    }

    @Test
    void shouldHandleAckMessage() {

        Message message = createAck("client-1", "Emirhan");

        handler.handle(message);

        assertEquals(1, receivedAcks.size());

        ReceivedAck ack = receivedAcks.getFirst();

        assertEquals("client-1", ack.senderId());
        assertEquals("Emirhan", ack.senderName());
        assertEquals(message.getTimestamp(), ack.timestamp());
    }

    @Test
    void shouldHandleMultipleAcks() {

        Message first = createAck("client-1", "Emirhan");
        Message second = createAck("client-3", "Yusuf");

        handler.handle(first);
        handler.handle(second);

        assertEquals(
                List.of(
                        new ReceivedAck(
                                "client-1",
                                "Emirhan",
                                first.getTimestamp()
                        ),
                        new ReceivedAck(
                                "client-3",
                                "Yusuf",
                                second.getTimestamp()
                        )
                ),
                receivedAcks
        );
    }

    @Test
    void shouldRejectInvYusufdMessageType() {

        Message message = createAck("client-1", "Emirhan");
        message.setType(MessageType.TEXT_MESSAGE);

        assertThrows(
                IllegalArgumentException.class,
                () -> handler.handle(message)
        );

        assertTrue(receivedAcks.isEmpty());
    }

    @Test
    void shouldRejectNullPayload() {

        Message message = createAck("client-1", "Emirhan");
        message.setPayload(null);

        assertThrows(
                IllegalArgumentException.class,
                () -> handler.handle(message)
        );

        assertTrue(receivedAcks.isEmpty());
    }

    @Test
    void shouldRejectNonEmptyPayload() {

        Message message = createAck("client-1", "Emirhan");
        message.setPayload(new byte[]{1, 2, 3});

        assertThrows(
                IllegalArgumentException.class,
                () -> handler.handle(message)
        );

        assertTrue(receivedAcks.isEmpty());
    }

    @Test
    void shouldRejectNullMessage() {

        assertThrows(
                NullPointerException.class,
                () -> handler.handle(null)
        );

        assertTrue(receivedAcks.isEmpty());
    }

    @Test
    void shouldRejectNullCallback() {

        assertThrows(
                NullPointerException.class,
                () -> new AckHandler(null)
        );
    }

    private Message createAck(
            String senderId,
            String senderName) {

        Message message = new Message(
                MessageType.ACK,
                CommunicationMode.INSECURE,
                senderId,
                "client-2",
                new byte[0]
        );

        message.setSenderName(senderName);

        return message;
    }
}