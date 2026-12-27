package securechat.core;

import java.io.IOException;
import java.net.SocketAddress;
import java.time.Duration;
import java.util.Optional;

public interface Connection extends AutoCloseable {

    String id();

    SocketAddress remoteAddress();

    void setReadTimeout(Duration timeout) throws IOException;

    Optional<byte[]> receive() throws IOException;

    void send(byte[] payload) throws IOException;

    boolean isOpen();

    @Override
    void close();
}
