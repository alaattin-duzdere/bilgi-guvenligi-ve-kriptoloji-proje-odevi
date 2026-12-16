package securechat.client.conversation;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

public final class ConversationManager {

    private final Map<String, Conversation> conversations =
            new LinkedHashMap<>();

    private String activePeerId;

    public Conversation getOrCreateConversation(String peerId) {
        validatePeerId(peerId);

        return conversations.computeIfAbsent(
                peerId,
                Conversation::new
        );
    }

    public Conversation selectConversation(String peerId) {
        Conversation conversation = getOrCreateConversation(peerId);

        activePeerId = peerId;
        conversation.markAsRead();

        return conversation;
    }

    public Conversation addIncomingMessage(ConversationMessage message) {
        Objects.requireNonNull(message, "Mesaj null olamaz");

        if (message.outgoing()) {
            throw new IllegalArgumentException(
                    "Gelen mesaj bekleniyor"
            );
        }

        Conversation conversation =
                getOrCreateConversation(message.senderId());

        conversation.updatePeerName(message.senderName());
        conversation.addMessage(message);

        if (!message.senderId().equals(activePeerId)) {
            conversation.incrementUnreadCount();
        }

        return conversation;
    }

    public Conversation addOutgoingMessage(
            String receiverId,
            ConversationMessage message
    ) {
        Objects.requireNonNull(message, "Mesaj null olamaz");

        if (!message.outgoing()) {
            throw new IllegalArgumentException(
                    "Giden mesaj bekleniyor"
            );
        }

        Conversation conversation =
                getOrCreateConversation(receiverId);

        conversation.addMessage(message);

        return conversation;
    }

    public Optional<Conversation> getConversation(String peerId) {
        return Optional.ofNullable(conversations.get(peerId));
    }

    public Optional<Conversation> getActiveConversation() {
        return Optional.ofNullable(conversations.get(activePeerId));
    }

    public List<Conversation> getConversations() {
        return List.copyOf(conversations.values());
    }

    public void clear() {
        conversations.clear();
        activePeerId = null;
    }

    private void validatePeerId(String peerId) {
        Objects.requireNonNull(peerId, "Alıcı ID'si null olamaz");

        if (peerId.isBlank()) {
            throw new IllegalArgumentException(
                    "Alıcı ID'si boş olamaz"
            );
        }
    }
}