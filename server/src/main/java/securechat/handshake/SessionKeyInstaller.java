package securechat.handshake;

import securechat.crypto.KeyExchangeMethod;
import securechat.session.Session;

@FunctionalInterface
public interface SessionKeyInstaller {
    /** key: AES-128 anahtarı. Asla loglanmamalı. */
    void install(Session session, KeyExchangeMethod method, byte[] key) throws HandshakeException;
}