package securechat.client.messaging;

import securechat.client.channel.MessageSender;
import securechat.protocol.Message;
import securechat.protocol.MessageType;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

public final class TextMessageService {

    private final MessageSender sender;

    public TextMessageService(MessageSender sender) {
        this.sender = Objects.requireNonNull(sender);
    }

    public void sendText(String receiverId, String text)
            throws IOException {

        Objects.requireNonNull(receiverId);
        Objects.requireNonNull(text);

        if (receiverId.isBlank()) {
            throw new IllegalArgumentException(
                    "Alıcı kimliği boş olamaz"
            );
        }

        if (text.isBlank()) {
            throw new IllegalArgumentException(
                    "Mesaj boş olamaz"
            );
        }

        Message message = new Message(
                MessageType.TEXT_MESSAGE,
                null,
                null,
                receiverId,
                text.getBytes(StandardCharsets.UTF_8)
        );

        sender.send(message);
    }
}