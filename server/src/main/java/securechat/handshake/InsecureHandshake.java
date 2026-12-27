package securechat.handshake;

import securechat.protocol.Message;
import securechat.session.Session;

/** Güvensiz modda anahtar yoktur; yapılacak bir şey de yoktur. */
public final class InsecureHandshake implements Handshake {
    @Override
    public void perform(Session session, Message hello) { }
}
