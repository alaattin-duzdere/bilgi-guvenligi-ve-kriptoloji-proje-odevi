package securechat.client.messaging;

import securechat.client.channel.MessageSender;
import securechat.protocol.Message;
import securechat.protocol.MessageType;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

public final class TextMessageService {

    private static final System.Logger LOG = System.getLogger(TextMessageService.class.getName());

    private final MessageSender sender;

    public TextMessageService(MessageSender sender) {
        this.sender = Objects.requireNonNull(sender);
    }

    public void sendText(String receiverId, String text) throws IOException {

        Objects.requireNonNull(receiverId);
        Objects.requireNonNull(text);

        if (receiverId.isBlank()) {
            throw new IllegalArgumentException("Alıcı kimliği boş olamaz");
        }

        if (text.isBlank()) {
            throw new IllegalArgumentException("Mesaj boş olamaz");
        }

        Message message = new Message(
                MessageType.TEXT_MESSAGE,
                null,
                null,
                receiverId,
                text.getBytes(StandardCharsets.UTF_8)
        );

        try {
            sender.send(message);

        } catch (IOException | IllegalStateException e) {
            LOG.log(System.Logger.Level.WARNING, "Metin mesajı gönderilemedi", e);
            throw e;
        }
        LOG.log(System.Logger.Level.INFO, "Metin mesajı gönderildi: {0}", receiverId);
    }
}