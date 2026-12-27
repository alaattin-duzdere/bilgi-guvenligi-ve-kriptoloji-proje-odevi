package securechat.protocol;

import java.io.Serializable;

/** clientId'yi sunucu verir; istemci bunu diğer istemciyle paylaşır. */
public record WelcomePayload(String clientId, String displayName) implements Serializable { }
