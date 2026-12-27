package securechat.protocol;

import java.io.Serializable;

public record ErrorPayload(ErrorCode code, String message) implements Serializable { }
