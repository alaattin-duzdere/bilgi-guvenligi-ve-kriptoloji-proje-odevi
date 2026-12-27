package securechat.client.channel;

import securechat.protocol.Message;

import java.io.IOException;
import java.util.Optional;

public interface MessageReceiver {

    Optional<Message> receive() throws IOException;
}