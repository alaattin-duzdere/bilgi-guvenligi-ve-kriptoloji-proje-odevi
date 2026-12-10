package securechat.channel;

import java.io.IOException;

/** Güvenli kanalda doğrulama/çözme hatası. IOException olduğu için bağlantı hata yoluyla kapanır. */
public final class ChannelSecurityException extends IOException {
    public ChannelSecurityException(String message) {
        super(message);
    }

    public ChannelSecurityException(String message, Throwable cause) {
        super(message, cause);
    }
}
