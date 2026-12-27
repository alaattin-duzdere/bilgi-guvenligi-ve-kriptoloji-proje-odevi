package securechat.client.dispatch;

import org.junit.jupiter.api.Test;
import securechat.protocol.Message;
import securechat.protocol.MessageType;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class MessageDispatcherTest {

    @Test
    void shouldDispatchToCorrectHandler() {

        List<Message> textMessages = new ArrayList<>();
        List<Message> errorMessages = new ArrayList<>();

        MessageDispatcher dispatcher = new MessageDispatcher(
                Map.of(
                        MessageType.TEXT_MESSAGE, textMessages::add,
                        MessageType.ERROR, errorMessages::add
                )
        );

        Message text = createMessage(MessageType.TEXT_MESSAGE);
        Message error = createMessage(MessageType.ERROR);

        dispatcher.dispatch(text);
        dispatcher.dispatch(error);

        assertEquals(List.of(text), textMessages);
        assertEquals(List.of(error), errorMessages);
    }

    @Test
    void shouldSupportMultipleTypesForSameHandler() {

        List<Message> fileMessages = new ArrayList<>();

        MessageHandler fileHandler = fileMessages::add;

        MessageDispatcher dispatcher = new MessageDispatcher(
                Map.of(
                        MessageType.FILE_START, fileHandler,
                        MessageType.FILE_CHUNK, fileHandler,
                        MessageType.FILE_END, fileHandler
                )
        );

        Message start = createMessage(MessageType.FILE_START);
        Message chunk = createMessage(MessageType.FILE_CHUNK);
        Message end = createMessage(MessageType.FILE_END);

        dispatcher.dispatch(start);
        dispatcher.dispatch(chunk);
        dispatcher.dispatch(end);

        assertEquals(
                List.of(start, chunk, end),
                fileMessages
        );
    }

    @Test
    void shouldRejectUnsupportedMessageType() {

        MessageDispatcher dispatcher =
                new MessageDispatcher(Map.of());

        Message message = createMessage(MessageType.ACK);

        assertThrows(
                IllegalArgumentException.class,
                () -> dispatcher.dispatch(message)
        );
    }

    @Test
    void shouldRejectNullMessage() {

        MessageDispatcher dispatcher =
                new MessageDispatcher(Map.of());

        assertThrows(
                NullPointerException.class,
                () -> dispatcher.dispatch(null)
        );
    }

    @Test
    void shouldRejectNullMessageType() {

        MessageDispatcher dispatcher =
                new MessageDispatcher(Map.of());

        Message message = new Message();

        assertThrows(
                NullPointerException.class,
                () -> dispatcher.dispatch(message)
        );
    }

    @Test
    void shouldPreserveHandlerMappings() {

        List<Message> receivedMessages = new ArrayList<>();

        Map<MessageType, MessageHandler> handlers =
                new EnumMap<>(MessageType.class);

        handlers.put(
                MessageType.TEXT_MESSAGE,
                receivedMessages::add
        );

        MessageDispatcher dispatcher =
                new MessageDispatcher(handlers);

        handlers.clear();

        Message message = createMessage(MessageType.TEXT_MESSAGE);

        dispatcher.dispatch(message);

        assertEquals(
                List.of(message),
                receivedMessages
        );
    }

    @Test
    void shouldPropagateHandlerException() {

        IllegalStateException failure =
                new IllegalStateException("Mesaj işleme hatası");

        MessageDispatcher dispatcher = new MessageDispatcher(
                Map.of(
                        MessageType.TEXT_MESSAGE,
                        message -> {
                            throw failure;
                        }
                )
        );

        Message message = createMessage(MessageType.TEXT_MESSAGE);

        IllegalStateException exception = assertThrows(
                IllegalStateException.class,
                () -> dispatcher.dispatch(message)
        );

        assertSame(failure, exception);
    }

    private Message createMessage(MessageType type) {

        Message message = new Message();
        message.setType(type);

        return message;
    }
}