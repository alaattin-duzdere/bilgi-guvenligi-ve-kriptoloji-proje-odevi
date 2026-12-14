package securechat.client.session;

import securechat.client.net.TcpClient;
import securechat.client.channel.PlainMessageChannel;
import securechat.client.channel.MessageChannel;
import securechat.codec.Codec;
import securechat.protocol.HelloPayload;
import securechat.protocol.WelcomePayload;
import securechat.protocol.Identities;
import securechat.protocol.Message;
import securechat.protocol.MessageType;
import securechat.crypto.CommunicationMode;

import java.io.IOException;
import java.util.Objects;
import java.util.Optional;

public final class ClientSessionManager implements AutoCloseable{

    private final TcpClient client;
    private final MessageChannel channel;
    private final Codec codec;

    private SessionState state = SessionState.DISCONNECTED;
    private ClientSession session;

    public ClientSessionManager(TcpClient client, Codec codec) {
        this.client = Objects.requireNonNull(client);
        this.codec = Objects.requireNonNull(codec);

        this.channel = new PlainMessageChannel(client, codec);
    }

    public ClientSession connect(
            String host,
            int port,
            String displayName,
            CommunicationMode mode
    ) throws IOException {

        if (state != SessionState.DISCONNECTED) {
            throw new IllegalStateException(
                    "İstemci zaten bağlı veya bağlantı kuruluyor"
            );
        }

        Objects.requireNonNull(mode, "İletişim modu boş olamaz");

        state = SessionState.CONNECTING;

        try {
            client.connect(host, port);

            state = SessionState.HANDSHAKING;

            sendHello(displayName, mode);

            session = receiveWelcome();

            state = SessionState.CONNECTED;

            return session;

        } catch (IOException | RuntimeException e) {

            try {
                channel.close();
            } catch (IOException closeException) {
                e.addSuppressed(closeException);
            } finally {
                session = null;
                state = SessionState.DISCONNECTED;
            }

            throw e;
        }
    }

    private void sendHello(String displayName, CommunicationMode mode) throws IOException {

        HelloPayload helloPayload = new HelloPayload(displayName);

        byte[] payload = codec.encode(helloPayload);

        Message hello = new Message(
                MessageType.HELLO,
                mode,
                null,
                Identities.SERVER,
                payload
        );

        channel.send(hello);
    }

    private ClientSession receiveWelcome() throws IOException {

        Message response = channel.receive().orElseThrow(
                () -> new IOException(
                        "WELCOME alınmadan bağlantı kapatıldı"
                )
        );

        if (response.getType() != MessageType.WELCOME) {
            throw new IOException(
                    "Beklenmeyen mesaj türü: " + response.getType()
            );
        }

        if (!Identities.SERVER.equals(response.getSenderId())) {
            throw new IOException("Geçersiz sunucu kimliği");
        }

        if (response.getPayload() == null) {
            throw new IOException("WELCOME içeriği bulunamadı");
        }

        WelcomePayload welcome = codec.decode(
                response.getPayload(),
                WelcomePayload.class
        );

        if (!Objects.equals(
                response.getReceiverId(),
                welcome.clientId()
        )) {
            throw new IOException("İstemci kimlikleri eşleşmiyor");
        }

        return new ClientSession(
                welcome.clientId(),
                welcome.displayName()
        );
    }

    public SessionState getState() {
        return state;
    }

    public Optional<ClientSession> getSession() {
        return Optional.ofNullable(session);
    }

    public void disconnect() throws IOException {
        try {
            channel.close();
        } finally {
            session = null;
            state = SessionState.DISCONNECTED;
        }
    }

    @Override
    public void close() throws IOException {
        disconnect();
    }
}