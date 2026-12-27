package securechat.dispatch;

import securechat.protocol.Message;
import securechat.protocol.MessageType;
import securechat.routing.Router;
import securechat.session.Session;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Set;

/**
 * Metni sunucu ekranına yazar, sonra alıcıya iletir.
 * Varsayım: payload UTF-8 metin baytlarıdır. Güvenli modda payload bu noktaya gelmeden kanal
 * tarafından çözülmüş olacak, yani bu sınıf şifreden habersiz kalacak.
 */
public final class TextHandler implements MessageHandler {

    private static final System.Logger LOG = System.getLogger(TextHandler.class.getName());
    private static final int MAX_LOGGED_CHARS = 200;

    private final Router router;

    public TextHandler(Router router) {
        this.router = router;
    }

    @Override
    public Set<MessageType> types() { return Set.of(MessageType.TEXT_MESSAGE); }

    @Override
    public void handle(Session from, Message message) throws IOException {
        if (message.getPayload() != null) {
            String text = new String(message.getPayload(), StandardCharsets.UTF_8)
                    .replaceAll("\\p{Cntrl}", " ");           // log satırı enjeksiyonunu engelle
            if (text.length() > MAX_LOGGED_CHARS) {
                text = text.substring(0, MAX_LOGGED_CHARS) + "...";
            }
            LOG.log(System.Logger.Level.INFO, "Metin [{0} -> {1}]: {2}",
                    from.clientId(), message.getReceiverId(), text);
        }
        router.route(from, message);
    }
}
