package securechat.client.messaging;

public record ReceivedAck(
        String senderId,
        String senderName,
        long timestamp
) {
}