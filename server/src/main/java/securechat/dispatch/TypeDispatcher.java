package securechat.dispatch;

import securechat.protocol.ErrorCode;
import securechat.protocol.Message;
import securechat.protocol.MessageType;
import securechat.message.ServerMessages;
import securechat.session.Session;

import java.io.IOException;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Mesajı tipine göre kayıtlı handler'a verir. Yeni tip = yeni handler kaydı; bu sınıf değişmez.
 * Kayıtlı olmayan tipler reddedilir (beyaz liste).
 */
public final class TypeDispatcher implements MessageDispatcher {

    private static final System.Logger LOG = System.getLogger(TypeDispatcher.class.getName());

    private final Map<MessageType, MessageHandler> handlers;
    private final ServerMessages serverMessages;

    public TypeDispatcher(List<MessageHandler> registered, ServerMessages serverMessages) {
        Map<MessageType, MessageHandler> map = new EnumMap<>(MessageType.class);
        for (MessageHandler handler : registered) {
            for (MessageType type : handler.types()) {
                if (map.putIfAbsent(type, handler) != null) {
                    throw new IllegalArgumentException("Aynı tip için birden çok handler: " + type);
                }
            }
        }
        this.handlers = Map.copyOf(map);          // değişmez: thread'ler arası güvenle okunur
        this.serverMessages = serverMessages;
    }

    @Override
    public void dispatch(Session from, Message message) throws IOException {
        MessageType type = message.getType();
        MessageHandler handler = (type == null) ? null : handlers.get(type);

        if (handler == null) {
            from.send(serverMessages.error(from.clientId(), ErrorCode.UNSUPPORTED_TYPE,
                    "Desteklenmeyen mesaj tipi: " + type));
            return;
        }

        try {
            handler.handle(from, message);
        } catch (RuntimeException e) {
            // Handler'daki bir hata tek istemcinin bağlantısını düşürmesin
            LOG.log(System.Logger.Level.ERROR, "Handler hatası: " + type, e);
            from.send(serverMessages.error(from.clientId(), ErrorCode.INTERNAL_ERROR, "Sunucu hatası"));
        }
    }
}
