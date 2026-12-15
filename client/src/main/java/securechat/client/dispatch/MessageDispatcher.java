package securechat.client.dispatch;

import securechat.protocol.Message;
import securechat.protocol.MessageType;

import java.util.Map;
import java.util.Objects;

public final class MessageDispatcher {

    private final Map<MessageType, MessageHandler> handlers;

    public MessageDispatcher(
            Map<MessageType, MessageHandler> handlers) {

        this.handlers = Map.copyOf(handlers);
    }

    public void dispatch(Message message) {

        Objects.requireNonNull(message);

        MessageType type = Objects.requireNonNull(
                message.getType()
        );

        MessageHandler handler = handlers.get(type);

        if (handler == null) {
            throw new IllegalArgumentException(
                    "Desteklenmeyen mesaj türü: " + type
            );
        }

        handler.handle(message);
    }
}