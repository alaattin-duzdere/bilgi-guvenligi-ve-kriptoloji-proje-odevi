package securechat.client.messaging;

public record ReceivedTextMessage(
        String senderId,
        String senderName,
        String text,
        long timestamp
) {
}