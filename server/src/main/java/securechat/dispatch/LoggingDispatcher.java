package securechat.dispatch;

import securechat.protocol.Message;
import securechat.session.Session;

/** Akışı görmek için; daha sonra yerini tip tabanlı dispatcher alır. */
public final class LoggingDispatcher implements MessageDispatcher {

    private static final System.Logger LOG = System.getLogger(LoggingDispatcher.class.getName());

    @Override
    public void dispatch(Session from, Message message) {
        LOG.log(System.Logger.Level.INFO, "{0} -> {1}", from.clientId(), message);
    }
}
