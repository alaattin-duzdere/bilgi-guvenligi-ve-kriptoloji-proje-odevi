package securechat.core;

import securechat.protocol.Message;
import java.io.IOException;
import java.util.Optional;

public interface MessageChannel extends AutoCloseable {

    String connectionId();

    Optional<Message> receive() throws IOException;

    void send(Message message) throws IOException;

    boolean isOpen();

    @Override
    void close();
}
