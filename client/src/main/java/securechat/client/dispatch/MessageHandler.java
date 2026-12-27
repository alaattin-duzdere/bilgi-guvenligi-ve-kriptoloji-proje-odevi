package securechat.client.dispatch;

import securechat.protocol.Message;

@FunctionalInterface
public interface MessageHandler {

    void handle(Message message);
}