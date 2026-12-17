package securechat.client.conversation;

import java.nio.file.Path;
import java.util.Objects;

public record ConversationMessage(
        String senderId,
        String senderName,
        String text,
        Path filePath,
        long timestamp,
        boolean outgoing
) {

    public ConversationMessage {
        Objects.requireNonNull(senderId, "Gönderici ID'si null olamaz");
        Objects.requireNonNull(senderName, "Gönderici adı null olamaz");

        if ((text == null) == (filePath == null)) {
            throw new IllegalArgumentException(
                    "Mesaj yalnızca metin veya dosya içermelidir"
            );
        }

        if (text != null && text.isBlank()) {
            throw new IllegalArgumentException(
                    "Mesaj içeriği boş olamaz"
            );
        }
    }

    public boolean isFile() {
        return filePath != null;
    }
}