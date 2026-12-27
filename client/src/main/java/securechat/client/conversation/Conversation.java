package securechat.client.conversation;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public final class Conversation {

    private final String peerId;
    private String peerName;

    private final List<ConversationMessage> messages = new ArrayList<>();

    private int unreadCount;

    Conversation(String peerId) {
        this.peerId = Objects.requireNonNull(peerId, "Alıcı ID'si null olamaz");
        this.peerName = peerId;
    }

    void updatePeerName(String peerName) {
        if (peerName != null && !peerName.isBlank()) {
            this.peerName = peerName;
        }
    }

    void addMessage(ConversationMessage message) {
        messages.add(Objects.requireNonNull(message, "Mesaj null olamaz"));
    }

    void incrementUnreadCount() {
        unreadCount++;
    }

    void markAsRead() {
        unreadCount = 0;
    }

    public String getPeerId() {
        return peerId;
    }

    public String getPeerName() {
        return peerName;
    }

    public List<ConversationMessage> getMessages() {
        return List.copyOf(messages);
    }

    public int getUnreadCount() {
        return unreadCount;
    }
}