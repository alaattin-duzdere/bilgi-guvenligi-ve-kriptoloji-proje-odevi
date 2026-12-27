package securechat.client.messaging;

import securechat.client.dispatch.MessageHandler;
import securechat.protocol.Message;
import securechat.protocol.MessageType;

import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.function.Consumer;

public final class TextHandler implements MessageHandler {

    private static final System.Logger LOG = System.getLogger(TextHandler.class.getName());

    private final Consumer<ReceivedTextMessage> onTextReceived;

    public TextHandler(Consumer<ReceivedTextMessage> onTextReceived) {

        this.onTextReceived = Objects.requireNonNull(onTextReceived);
    }

    @Override
    public void handle(Message message) {

        Objects.requireNonNull(message);

        if (message.getType() != MessageType.TEXT_MESSAGE) {
            throw new IllegalArgumentException("Geçersiz mesaj türü");
        }

        byte[] payload = Objects.requireNonNull(message.getPayload(), "Mesaj içeriği bulunamadı");

        String text = new String(payload, StandardCharsets.UTF_8);

        ReceivedTextMessage receivedMessage =
                new ReceivedTextMessage(
                        message.getSenderId(),
                        message.getSenderName(),
                        text,
                        message.getTimestamp()
                );

        LOG.log(System.Logger.Level.INFO, "Metin mesajı alındı: {0}", receivedMessage.senderId());
        onTextReceived.accept(receivedMessage);
    }
}