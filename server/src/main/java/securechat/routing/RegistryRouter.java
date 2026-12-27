package securechat.routing;

import securechat.protocol.ErrorCode;
import securechat.protocol.Message;
import securechat.message.ServerMessages;
import securechat.session.Session;
import securechat.session.SessionRegistry;

import java.io.IOException;
import java.util.Optional;

public final class RegistryRouter implements Router {

    private static final System.Logger LOG = System.getLogger(RegistryRouter.class.getName());

    private final SessionRegistry registry;
    private final ServerMessages serverMessages;

    public RegistryRouter(SessionRegistry registry, ServerMessages serverMessages) {
        this.registry = registry;
        this.serverMessages = serverMessages;
    }

    @Override
    public void route(Session from, Message message) throws IOException {
        String target = message.getReceiverId();
        if (target == null || target.isBlank()) {
            reject(from, ErrorCode.RECEIVER_NOT_FOUND, "Alıcı belirtilmedi");
            return;
        }

        Optional<Session> receiver = registry.find(target);
        if (receiver.isEmpty()) {
            reject(from, ErrorCode.RECEIVER_NOT_FOUND, "Alıcı bulunamadı: " + target);
            return;
        }

        try {
            receiver.get().send(message);          // alıcının kanalı: güvenliyse kendi anahtarıyla şifreler
        } catch (IOException e) {
            LOG.log(System.Logger.Level.WARNING, "İletim başarısız: " + from.clientId() + " -> " + target, e);
            reject(from, ErrorCode.DELIVERY_FAILED, "Mesaj alıcıya iletilemedi: " + target);
        }
    }

    private void reject(Session from, ErrorCode code, String text) throws IOException {
        from.send(serverMessages.error(from.clientId(), code, text));
    }
}
