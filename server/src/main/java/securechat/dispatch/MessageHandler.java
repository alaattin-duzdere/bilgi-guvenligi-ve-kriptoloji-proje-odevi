package securechat.dispatch;

import securechat.protocol.Message;
import securechat.protocol.MessageType;
import securechat.session.Session;

import java.io.IOException;
import java.util.Set;

/** Belirli mesaj tiplerini işleyen birim. Durumsuz olmalı; birçok bağlantı aynı örneği paylaşır. */
public interface MessageHandler {

    /** Bu handler'ın işlediği tipler. Aynı tipi iki handler iddia edemez. */
    Set<MessageType> types();

    void handle(Session from, Message message) throws IOException;
}
