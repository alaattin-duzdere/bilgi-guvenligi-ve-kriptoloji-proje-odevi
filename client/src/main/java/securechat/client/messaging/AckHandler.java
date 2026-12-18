package securechat.client.messaging;

import securechat.client.dispatch.MessageHandler;
import securechat.protocol.Message;
import securechat.protocol.MessageType;

import java.util.Objects;
import java.util.function.Consumer;

public final class AckHandler implements MessageHandler {

    private static final System.Logger LOG = System.getLogger(AckHandler.class.getName());
    private final Consumer<ReceivedAck> onAckReceived;

    public AckHandler(
            Consumer<ReceivedAck> onAckReceived) {

        this.onAckReceived =
                Objects.requireNonNull(onAckReceived);
    }

    @Override
    public void handle(Message message) {

        Objects.requireNonNull(message);

        if (message.getType() != MessageType.ACK) {
            throw new IllegalArgumentException(
                    "Geçersiz mesaj türü"
            );
        }

        byte[] payload = message.getPayload();

        if (payload == null || payload.length != 0) {
            throw new IllegalArgumentException(
                    "Geçersiz ACK içeriği"
            );
        }

        ReceivedAck ack = new ReceivedAck(
                message.getSenderId(),
                message.getSenderName(),
                message.getTimestamp()
        );

        LOG.log(System.Logger.Level.INFO, "Teslim onayı alındı: {0}", ack.senderId());

        onAckReceived.accept(ack);
    }
}