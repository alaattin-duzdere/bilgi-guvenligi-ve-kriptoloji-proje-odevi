package securechat.client.error;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import securechat.codec.Codec;
import securechat.codec.CodecException;
import securechat.codec.JavaSerializationCodec;
import securechat.crypto.CommunicationMode;
import securechat.protocol.ErrorCode;
import securechat.protocol.ErrorPayload;
import securechat.protocol.Message;
import securechat.protocol.MessageType;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ErrorHandlerTest {

    private Codec codec;
    private List<ErrorPayload> receivedErrors;
    private ErrorHandler handler;

    @BeforeEach
    void setUp() {
        codec = new JavaSerializationCodec();
        receivedErrors = new ArrayList<>();
        handler = new ErrorHandler(codec, receivedErrors::add);
    }

    @Test
    void shouldHandleErrorMessage() throws CodecException {

        ErrorPayload error = new ErrorPayload(
                ErrorCode.RECEIVER_NOT_FOUND,
                "Alıcı bulunamadı"
        );

        handler.handle(createMessage(error));

        assertEquals(1, receivedErrors.size());
        assertEquals(error, receivedErrors.getFirst());
    }

    @Test
    void shouldHandleMultipleErrors() throws CodecException {

        ErrorPayload first = new ErrorPayload(
                ErrorCode.RECEIVER_NOT_FOUND,
                "Alıcı bulunamadı"
        );

        ErrorPayload second = new ErrorPayload(
                ErrorCode.DELIVERY_FAILED,
                "Mesaj iletilemedi"
        );

        handler.handle(createMessage(first));
        handler.handle(createMessage(second));

        assertEquals(
                List.of(first, second),
                receivedErrors
        );
    }

    @Test
    void shouldRejectInvalidMessageType()
            throws CodecException {

        Message message = createMessage(
                new ErrorPayload(
                        ErrorCode.RECEIVER_NOT_FOUND,
                        "Alıcı bulunamadı"
                )
        );

        message.setType(MessageType.TEXT_MESSAGE);

        assertThrows(
                IllegalArgumentException.class,
                () -> handler.handle(message)
        );

        assertTrue(receivedErrors.isEmpty());
    }

    @Test
    void shouldRejectNullPayload() {

        Message message = new Message();
        message.setType(MessageType.ERROR);
        message.setPayload(null);

        assertThrows(
                NullPointerException.class,
                () -> handler.handle(message)
        );

        assertTrue(receivedErrors.isEmpty());
    }

    @Test
    void shouldRejectMalformedPayload() {

        Message message = new Message();
        message.setType(MessageType.ERROR);
        message.setPayload(new byte[]{1, 2, 3});

        IllegalStateException exception = assertThrows(
                IllegalStateException.class,
                () -> handler.handle(message)
        );

        assertInstanceOf(
                CodecException.class,
                exception.getCause()
        );

        assertTrue(receivedErrors.isEmpty());
    }

    @Test
    void shouldRejectUnexpectedPayloadType()
            throws CodecException {

        Message message = new Message();
        message.setType(MessageType.ERROR);
        message.setPayload(codec.encode("Geçersiz içerik"));

        IllegalStateException exception = assertThrows(
                IllegalStateException.class,
                () -> handler.handle(message)
        );

        assertInstanceOf(
                CodecException.class,
                exception.getCause()
        );

        assertTrue(receivedErrors.isEmpty());
    }

    @Test
    void shouldRejectNullMessage() {

        assertThrows(
                NullPointerException.class,
                () -> handler.handle(null)
        );

        assertTrue(receivedErrors.isEmpty());
    }

    private Message createMessage(ErrorPayload error)
            throws CodecException {

        return new Message(
                MessageType.ERROR,
                CommunicationMode.INSECURE,
                "server",
                "client-1",
                codec.encode(error)
        );
    }
}