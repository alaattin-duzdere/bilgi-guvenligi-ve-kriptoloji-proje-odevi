package securechat.client.channel;

import securechat.protocol.Message;

import java.io.IOException;
import java.util.Optional;

public interface MessageChannel extends AutoCloseable {

    void send(Message message) throws IOException;

    Optional<Message> receive() throws IOException;

    boolean isOpen();

    @Override
    void close() throws IOException;
}