package securechat.dispatch;

import securechat.protocol.Message;
import securechat.session.Session;

import java.io.IOException;

/**
 * Session'ı kurulmuş bir istemciden gelen mesajı işler (Aşama 4: tipe göre handler'lara yönlendirme).
 * message.senderId bu noktada sunucu tarafından zaten doğrulanıp yazılmıştır.
 *
 * Sözleşme: alıcı bulunamadı gibi kurtarılabilir durumlarda exception fırlatmaz,
 * göndericiye ERROR mesajı yollar. IOException yalnızca göndericinin kendi bağlantısı bozulduysa beklenir.
 */
@FunctionalInterface
public interface MessageDispatcher {
    void dispatch(Session from, Message message) throws IOException;
}
