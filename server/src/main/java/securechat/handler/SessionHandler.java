package securechat.handler;

import securechat.codec.Codec;
import securechat.codec.CodecException;
import securechat.crypto.CommunicationMode;
import securechat.handshake.Handshake;
import securechat.handshake.HandshakeException;
import securechat.protocol.ErrorCode;
import securechat.protocol.HelloPayload;
import securechat.protocol.Message;
import securechat.protocol.MessageType;
import securechat.core.ChannelFactory;
import securechat.core.Connection;
import securechat.core.ConnectionHandler;
import securechat.core.MessageChannel;
import securechat.dispatch.MessageDispatcher;
import securechat.message.ServerMessages;
import securechat.session.ClientIdGenerator;
import securechat.session.Session;
import securechat.session.SessionListener;
import securechat.session.SessionRegistry;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Bağlantının yaşam döngüsü: HELLO bekle -> kimlik ata -> WELCOME gönder -> kaydet -> mesaj döngüsü -> temizle.
 * Mesajın ne yapılacağına karışmaz, onu MessageDispatcher yapar.
 */
public final class SessionHandler implements ConnectionHandler {

    private static final int MAX_DISPLAY_NAME = 32;

    private final ChannelFactory channels;
    private final Codec codec;
    private final ServerMessages serverMessages;
    private final ClientIdGenerator ids;
    private final SessionRegistry registry;
    private final MessageDispatcher dispatcher;
    private final List<SessionListener> listeners;
    private final Map<CommunicationMode, Handshake> handshakes;
    private final Duration openTimeout;

    public SessionHandler(ChannelFactory channels, Codec codec, ServerMessages serverMessages,
                          ClientIdGenerator ids, SessionRegistry registry,
                          MessageDispatcher dispatcher, List<SessionListener> listeners,
                          Map<CommunicationMode, Handshake> handshakes, Duration openTimeout) {
        this.channels = channels;
        this.codec = codec;
        this.serverMessages = serverMessages;
        this.ids = ids;
        this.registry = registry;
        this.dispatcher = dispatcher;
        this.listeners = List.copyOf(listeners);
        this.handshakes = Map.copyOf(handshakes);
        this.openTimeout = openTimeout;
    }

    @Override
    public void handle(Connection connection) throws Exception {
        MessageChannel channel = channels.create(connection);

        Session session = openSession(connection, channel);
        if (session == null) {
            return;
        }

        try {
            listeners.forEach(l -> l.onOpen(session));
            Optional<Message> next;
            // Her turda session.channel() okunur: kanal değişirse (güvenli mod) döngü fark eder
            while ((next = session.channel().receive()).isPresent()) {
                Message message = next.get();
                message.setSenderId(session.clientId());
                message.setSenderName(session.displayName());
                dispatcher.dispatch(session, message);
            }
        } finally {
            registry.remove(session.clientId());
            listeners.forEach(l -> l.onClose(session));
        }
    }

    /** HELLO'yu doğrular, el sıkışmayı yürütür, WELCOME gönderir, kaydeder. Başarısızsa null döner. */
    private Session openSession(Connection connection, MessageChannel channel) throws Exception {
        connection.setReadTimeout(openTimeout);

        Optional<Message> first = channel.receive();
        if (first.isEmpty()) {
            return null;
        }

        Message hello = first.get();
        if (hello.getType() != MessageType.HELLO) {
            channel.send(serverMessages.error(null, ErrorCode.PROTOCOL_VIOLATION, "İlk mesaj HELLO olmalı"));
            return null;
        }

        HelloPayload payload;
        try {
            payload = codec.decode(hello.getPayload(), HelloPayload.class);
        } catch (CodecException e) {
            channel.send(serverMessages.error(null, ErrorCode.PROTOCOL_VIOLATION, "Geçersiz HELLO içeriği"));
            return null;
        }

        Handshake handshake = (hello.getMode() == null) ? null : handshakes.get(hello.getMode());
        if (handshake == null) {
            channel.send(serverMessages.error(null, ErrorCode.PROTOCOL_VIOLATION,
                    "HELLO'da geçerli bir iletişim modu bulunmalı"));
            return null;
        }

        String clientId = ids.next();
        Session session = new Session(clientId, normalize(payload.displayName(), clientId),
                connection.id(), channel);

        try {
            handshake.perform(session, hello);
        } catch (HandshakeException e) {
            channel.send(serverMessages.error(clientId, e.code(), e.getMessage()));
            return null;
        }

        connection.setReadTimeout(Duration.ZERO);              // artık boşta beklemek normal
        session.send(serverMessages.welcome(session));
        registry.register(session);
        return session;
    }

    /** İstemciden gelen ad güvenilmez girdidir: kırp, kısalt, boşsa kimliği kullan. */
    private static String normalize(String requested, String fallback) {
        if (requested == null) return fallback;
        String name = requested.strip().replaceAll("\\p{Cntrl}", "");
        if (name.isEmpty()) return fallback;
        return name.length() > MAX_DISPLAY_NAME ? name.substring(0, MAX_DISPLAY_NAME) : name;
    }
}
