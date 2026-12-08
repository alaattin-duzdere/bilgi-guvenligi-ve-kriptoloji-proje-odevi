package securechat.client.channel;

import securechat.client.net.TcpClient;
import securechat.codec.Codec;
import securechat.protocol.Message;

import java.io.IOException;
import java.util.Objects;
import java.util.Optional;

public final class ClientMessageChannel implements AutoCloseable {

    private final TcpClient client;
    private final Codec codec;

    public ClientMessageChannel(TcpClient client, Codec codec) {
        this.client = Objects.requireNonNull(client);
        this.codec = Objects.requireNonNull(codec);
    }

    public void send(Message message) throws IOException {
        byte[] data = codec.encode(message);
        client.send(data);
    }

    public Optional<Message> receive() throws IOException {
        Optional<byte[]> data = client.receive();

        if (data.isEmpty()) {
            return Optional.empty();
        }

        Message message = codec.decode(data.get(), Message.class);

        return Optional.of(message);
    }

    public boolean isOpen() {
        return client.isConnected();
    }

    @Override
    public void close() throws IOException {
        client.close();
    }
}