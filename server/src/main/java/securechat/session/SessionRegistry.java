package securechat.session;

import java.util.Collection;
import java.util.Optional;

/** "Şu an kim bağlı" bilgisinin tek sahibi. Thread-safe olmak zorundadır. */
public interface SessionRegistry {

    /** Aynı clientId zaten varsa IllegalStateException. */
    void register(Session session);

    void remove(String clientId);

    Optional<Session> find(String clientId);

    Collection<Session> all();
}
