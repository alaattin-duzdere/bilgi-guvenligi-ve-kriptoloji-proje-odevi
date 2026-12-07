package securechat.session;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public final class InMemorySessionRegistry implements SessionRegistry {

    private final Map<String, Session> sessions = new ConcurrentHashMap<>();

    @Override
    public void register(Session session) {
        if (sessions.putIfAbsent(session.clientId(), session) != null) {
            throw new IllegalStateException("Kimlik zaten kayıtlı: " + session.clientId());
        }
    }

    @Override
    public void remove(String clientId) {
        sessions.remove(clientId);
    }

    @Override
    public Optional<Session> find(String clientId) {
        return Optional.ofNullable(sessions.get(clientId));
    }

    @Override
    public Collection<Session> all() {
        return List.copyOf(sessions.values());   // anlık kopya: dolaşırken liste değişse de güvenli
    }
}
