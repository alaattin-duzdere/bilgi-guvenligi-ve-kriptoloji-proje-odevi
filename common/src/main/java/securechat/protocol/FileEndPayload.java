package securechat.protocol;

import java.io.Serializable;

public record FileEndPayload(String fileId, byte[] sha256) implements Serializable { }