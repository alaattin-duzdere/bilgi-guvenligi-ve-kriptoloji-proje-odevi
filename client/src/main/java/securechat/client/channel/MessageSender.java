package securechat.client.channel;

import securechat.protocol.Message;

import java.io.IOException;

public interface MessageSender {

    void send(Message message) throws IOException;
}