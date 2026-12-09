package securechat.handshake;

import securechat.crypto.CommunicationMode;
import securechat.crypto.KeyExchange;
import securechat.crypto.KeyExchangeMethod;
import securechat.protocol.ErrorCode;
import securechat.protocol.Identities;
import securechat.protocol.Message;
import securechat.protocol.MessageType;
import securechat.session.Session;

import java.io.EOFException;
import java.io.IOException;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Güvenli mod: INIT -> RESPONSE -> COMPLETE. Yöntem sunucuya KeyExchange fabrikasından gelir;
 * yeni yöntem = Main'de yeni bir fabrika kaydı, bu sınıf değişmez.
 * KeyExchange örnekleri durumludur, bu yüzden her el sıkışma kendi örneğini üretir.
 */
public final class KeyExchangeHandshake implements Handshake {

    private static final System.Logger LOG = System.getLogger(KeyExchangeHandshake.class.getName());

    private static final int MAX_KEX_PAYLOAD = 16 * 1024;

    private final Map<KeyExchangeMethod, Supplier<KeyExchange>> factories;
    private final SessionKeyInstaller installer;

    public KeyExchangeHandshake(Map<KeyExchangeMethod, Supplier<KeyExchange>> factories,
                                SessionKeyInstaller installer) {
        this.factories = Map.copyOf(factories);
        this.installer = installer;
    }

    @Override
    public void perform(Session session, Message hello) throws IOException, HandshakeException {
        KeyExchangeMethod method = hello.getKexMethod();
        Supplier<KeyExchange> factory = (method == null) ? null : factories.get(method);
        if (factory == null) {
            throw new HandshakeException(ErrorCode.UNSUPPORTED_KEX_METHOD,
                    "Desteklenmeyen anahtar değişim yöntemi: " + method);
        }

        KeyExchange kex = factory.get();                         // bu el sıkışmaya özel örnek
        if (kex.getMethod() != method) {
            throw new IllegalStateException("Fabrika yanlış yöntem üretti: " + kex.getMethod() + " != " + method);
        }

        byte[] key;
        try {
            long t0 = System.nanoTime();
            byte[] serverPublic = kex.serverGeneratePublicKey();
            long t1 = System.nanoTime();
            session.send(message(MessageType.KEY_EXCHANGE_INIT, session, method, serverPublic));

            Message response = awaitResponse(session, method);
            long t2 = System.nanoTime();
            key = kex.serverDeriveKey(response.getPayload());
            long t3 = System.nanoTime();

            LOG.log(System.Logger.Level.INFO,
                    "KEX {0}: üretim {1} ms, INIT->RESPONSE {2} ms, türetme {3} ms, INIT {4} B, RESPONSE {5} B",
                    method, (t1 - t0) / 1_000_000, (t2 - t1) / 1_000_000, (t3 - t2) / 1_000_000,
                    serverPublic.length, response.getPayload().length);
        } catch (HandshakeException | IOException e) {
            throw e;
        } catch (Exception e) {
            // KeyExchange arayüzü Exception fırlatabiliyor (kötü biçimli istemci verisi dahil)
            throw new HandshakeException(ErrorCode.HANDSHAKE_FAILED, "Anahtar değişimi başarısız", e);
        }

        session.send(message(MessageType.KEY_EXCHANGE_COMPLETE, session, method, new byte[0]));
        installer.install(session, method, key);
    }

    private Message awaitResponse(Session session, KeyExchangeMethod method)
            throws IOException, HandshakeException {
        Optional<Message> reply = session.channel().receive();
        if (reply.isEmpty()) {
            throw new EOFException("İstemci el sıkışma sırasında ayrıldı");
        }
        Message m = reply.get();
        if (m.getType() != MessageType.KEY_EXCHANGE_RESPONSE) {
            throw new HandshakeException(ErrorCode.PROTOCOL_VIOLATION,
                    "Beklenen KEY_EXCHANGE_RESPONSE, gelen: " + m.getType());
        }
        if (m.getKexMethod() != method) {
            throw new HandshakeException(ErrorCode.PROTOCOL_VIOLATION, "Yöntem HELLO ile uyuşmuyor");
        }
        byte[] p = m.getPayload();
        if (p == null || p.length == 0 || p.length > MAX_KEX_PAYLOAD) {
            throw new HandshakeException(ErrorCode.PROTOCOL_VIOLATION, "Geçersiz anahtar verisi");
        }
        return m;
    }

    private static Message message(MessageType type, Session session, KeyExchangeMethod method, byte[] payload) {
        Message m = new Message(type, CommunicationMode.SECURE, Identities.SERVER, session.clientId(), payload);
        m.setKexMethod(method);
        return m;
    }
}
