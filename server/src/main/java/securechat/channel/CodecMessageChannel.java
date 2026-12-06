package securechat.channel;

import securechat.codec.Codec;
import securechat.core.Connection;
import securechat.core.MessageChannel;
import securechat.protocol.Message;

import java.io.IOException;
import java.util.Optional;

public final class CodecMessageChannel implements MessageChannel {

    private final Connection connection;
    private final Codec codec;

    public CodecMessageChannel(Connection connection, Codec codec) {
        this.connection = connection;
        this.codec = codec;
    }

    @Override
    public String connectionId() {
        return connection.id();
    }

    @Override
    public Optional<Message> receive() throws IOException {
        Optional<byte[]> frame = connection.receive();
        if (frame.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(codec.decode(frame.get(), Message.class));
    }

    @Override
    public void send(Message message) throws IOException {
        connection.send(codec.encode(message));
    }

    @Override
    public boolean isOpen() {
        return connection.isOpen();
    }

    @Override
    public void close() {
        connection.close();
    }
}
