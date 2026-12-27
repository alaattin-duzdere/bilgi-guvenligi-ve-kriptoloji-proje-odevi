package securechat.routing;

import securechat.protocol.Message;
import securechat.session.Session;

import java.io.IOException;

/**
 * Mesajı alıcısına ulaştırır. Alıcı bulunamaz veya ona yazılamazsa istisna fırlatmaz,
 * göndericiye ERROR mesajı yollar. IOException yalnızca göndericinin kendi bağlantısı bozulursa gelir.
 */
public interface Router {
    void route(Session from, Message message) throws IOException;
}
