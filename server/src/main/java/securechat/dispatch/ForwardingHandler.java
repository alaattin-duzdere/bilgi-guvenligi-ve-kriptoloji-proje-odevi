package securechat.dispatch;

import securechat.protocol.Message;
import securechat.protocol.MessageType;
import securechat.routing.Router;
import securechat.session.Session;

import java.io.IOException;
import java.util.Set;

/** Mesaja dokunmadan alıcıya iletir. Hangi tipleri ileteceği Main'de verilir. */
public final class ForwardingHandler implements MessageHandler {

    private final Set<MessageType> types;
    private final Router router;

    public ForwardingHandler(Set<MessageType> types, Router router) {
        this.types = Set.copyOf(types);
        this.router = router;
    }

    @Override
    public Set<MessageType> types() { return types; }

    @Override
    public void handle(Session from, Message message) throws IOException {
        router.route(from, message);
    }
}
