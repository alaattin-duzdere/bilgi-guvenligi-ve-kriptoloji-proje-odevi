package securechat.client.channel;

import java.io.IOException;

public interface MessageChannel
        extends MessageSender, MessageReceiver, AutoCloseable {

    boolean isOpen();

    @Override
    void close() throws IOException;
}