package securechat.client.transfer;

import java.nio.file.Path;

public record ReceivedFile(
        String senderId,
        String senderName,
        String fileId,
        String fileName,
        Path filePath,
        long fileSize,
        long timestamp
) {
}