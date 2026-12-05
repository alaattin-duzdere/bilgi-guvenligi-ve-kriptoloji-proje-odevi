package securechat.protocol;

import java.io.Serializable;

/** İstemcinin ilk mesajı. displayName boş olabilir. */
public record HelloPayload(String displayName) implements Serializable { }
