package securechat.handshake;

import securechat.protocol.Message;
import securechat.session.Session;

import java.io.IOException;

/**
 * Bir iletişim modunun el sıkışması. Session henüz kayıtlı değildir, kanalı düzdür.
 * Başarıyla dönerse session kullanıma hazırdır. Protokol hatasında HandshakeException fırlatır;
 * SessionHandler bunu istemciye ERROR olarak iletir.
 */
public interface Handshake {
    void perform(Session session, Message hello) throws IOException, HandshakeException;
}
