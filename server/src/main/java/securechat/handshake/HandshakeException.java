package securechat.handshake;

import securechat.protocol.ErrorCode;

/** Mesajı istemciye gösterilecek, bu yüzden iç ayrıntı içermemeli. */
public final class HandshakeException extends Exception {

    private final ErrorCode code;

    public HandshakeException(ErrorCode code, String message) {
        super(message);
        this.code = code;
    }

    public HandshakeException(ErrorCode code, String message, Throwable cause) {
        super(message, cause);
        this.code = code;
    }

    public ErrorCode code() { return code; }
}

