package securechat.client.session;

import securechat.client.net.TcpClient;
import securechat.client.channel.PlainMessageChannel;
import securechat.client.channel.MessageChannel;
import securechat.client.channel.MessageSender;
import securechat.client.channel.MessageReceiver;
import securechat.client.channel.SessionMessageChannel;
import securechat.client.handshake.ClientHandshake;
import securechat.codec.Codec;
import securechat.protocol.HelloPayload;
import securechat.protocol.WelcomePayload;
import securechat.protocol.Identities;
import securechat.protocol.Message;
import securechat.protocol.MessageType;
import securechat.crypto.CommunicationMode;
import securechat.crypto.KeyExchangeMethod;

import java.io.IOException;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;

public final class ClientSessionManager implements AutoCloseable {

    private final Supplier<TcpClient> clientFactory;
    private final Codec codec;
    private final Map<CommunicationMode, ClientHandshake> handshakes;
    private final SessionMessageChannel messaging;

    private volatile SessionSnapshot snapshot =
            new SessionSnapshot(
                    SessionState.DISCONNECTED,
                    null,
                    null
            );

    private record SessionSnapshot(
            SessionState state,
            MessageChannel channel,
            ClientSession session
    ) {
    }

    public ClientSessionManager(
            Supplier<TcpClient> clientFactory,
            Codec codec,
            Map<CommunicationMode, ClientHandshake> handshakes
    ) {
        this.clientFactory = Objects.requireNonNull(clientFactory);
        this.codec = Objects.requireNonNull(codec);
        this.handshakes = Map.copyOf(handshakes);

        this.messaging = new SessionMessageChannel(
                this::getActiveChannel
        );
    }

    public synchronized ClientSession connect(
            String host,
            int port,
            String displayName,
            CommunicationMode mode,
            KeyExchangeMethod kexMethod
    ) throws IOException {

        if (snapshot.state() != SessionState.DISCONNECTED) {
            throw new IllegalStateException(
                    "İstemci zaten bağlı veya bağlantı kuruluyor"
            );
        }

        Objects.requireNonNull(mode, "İletişim modu boş olamaz");

        ClientHandshake handshake = handshakes.get(mode);

        if (handshake == null) {
            throw new IllegalArgumentException(
                    "Desteklenmeyen iletişim modu: " + mode
            );
        }

        if (mode == CommunicationMode.SECURE && kexMethod == null) {
            throw new IllegalArgumentException(
                    "Anahtar değişim yöntemi belirtilmelidir"
            );
        }

        snapshot = new SessionSnapshot(
                SessionState.CONNECTING,
                null,
                null
        );

        MessageChannel channel = null;

        try {
            TcpClient client = Objects.requireNonNull(
                    clientFactory.get()
            );

            channel = new PlainMessageChannel(client, codec);

            client.connect(host, port);

            snapshot = new SessionSnapshot(
                    SessionState.HANDSHAKING,
                    null,
                    null
            );

            sendHello(channel, displayName, mode, kexMethod);

            channel = handshake.perform(channel, kexMethod);

            ClientSession session = receiveWelcome(channel);

            snapshot = new SessionSnapshot(
                    SessionState.CONNECTED,
                    channel,
                    session
            );

            return session;

        } catch (IOException | RuntimeException e) {

            try {
                if (channel != null) {
                    channel.close();
                }
            } catch (IOException closeException) {
                e.addSuppressed(closeException);
            } finally {
                clearSession();
            }

            throw e;
        }
    }

    private void sendHello(
            MessageChannel channel,
            String displayName,
            CommunicationMode mode,
            KeyExchangeMethod kexMethod
    ) throws IOException {

        HelloPayload helloPayload = new HelloPayload(displayName);

        byte[] payload = codec.encode(helloPayload);

        Message hello = new Message(
                MessageType.HELLO,
                mode,
                null,
                Identities.SERVER,
                payload
        );

        hello.setKexMethod(kexMethod);

        channel.send(hello);
    }

    private ClientSession receiveWelcome(
            MessageChannel channel
    ) throws IOException {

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

    private MessageChannel getActiveChannel() {

        SessionSnapshot active = snapshot;

        if (active.state() != SessionState.CONNECTED) {
            throw new IllegalStateException(
                    "Aktif oturum bulunamadı"
            );
        }

        return active.channel();
    }

    public MessageSender getMessageSender() {
        return messaging;
    }

    public MessageSender getSessionBoundSender() {
        return getActiveChannel();
    }

    public MessageReceiver getMessageReceiver() {
        return messaging;
    }

    public SessionState getState() {
        return snapshot.state();
    }

    public Optional<ClientSession> getSession() {
        return Optional.ofNullable(snapshot.session());
    }

    private void clearSession() {
        snapshot = new SessionSnapshot(
                SessionState.DISCONNECTED,
                null,
                null
        );
    }

    public synchronized void disconnect() throws IOException {

        SessionSnapshot active = snapshot;

        clearSession();

        if (active.channel() != null) {
            active.channel().close();
        }
    }

    @Override
    public void close() throws IOException {
        disconnect();
    }
}