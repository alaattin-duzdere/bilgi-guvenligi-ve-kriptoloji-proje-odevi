package securechat.client.messaging;

import securechat.client.channel.MessageSender;
import securechat.protocol.Message;
import securechat.protocol.MessageType;

import java.io.IOException;
import java.util.Objects;

public final class AckMessageService {

    private static final System.Logger LOG = System.getLogger(AckMessageService.class.getName());

    private final MessageSender sender;

    public AckMessageService(MessageSender sender) {
        this.sender = Objects.requireNonNull(sender);
    }

    public void sendAck(String receiverId) throws IOException {
        Objects.requireNonNull(receiverId);

        if (receiverId.isBlank()) {
            throw new IllegalArgumentException("Alıcı kimliği boş olamaz");
        }

        Message message = new Message(
                MessageType.ACK,
                null,
                null,
                receiverId,
                new byte[0]
        );

        try {
            sender.send(message);
        } catch (IOException | IllegalStateException e) {
            LOG.log(System.Logger.Level.WARNING, "Teslim onayı gönderilemedi", e);
            throw e;
        }

        LOG.log(System.Logger.Level.INFO, "Teslim onayı gönderildi: {0}", receiverId);
    }
}