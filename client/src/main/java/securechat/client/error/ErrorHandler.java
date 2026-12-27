package securechat.client.error;

import securechat.client.dispatch.MessageHandler;
import securechat.codec.Codec;
import securechat.codec.CodecException;
import securechat.protocol.ErrorPayload;
import securechat.protocol.Message;
import securechat.protocol.MessageType;

import java.util.Objects;
import java.util.function.Consumer;

public final class ErrorHandler implements MessageHandler {

    private static final System.Logger LOG = System.getLogger(ErrorHandler.class.getName());

    private final Codec codec;
    private final Consumer<ErrorPayload> onErrorReceived;

    public ErrorHandler(Codec codec, Consumer<ErrorPayload> onErrorReceived) {
        this.codec = Objects.requireNonNull(codec);
        this.onErrorReceived = Objects.requireNonNull(onErrorReceived);
    }

    @Override
    public void handle(Message message) {

        Objects.requireNonNull(message);

        if (message.getType() != MessageType.ERROR) {
            throw new IllegalArgumentException("Geçersiz mesaj türü");
        }

        byte[] payload = Objects.requireNonNull(message.getPayload(), "Hata mesajı içeriği bulunamadı");

        ErrorPayload error;

        try {
            error = codec.decode(payload, ErrorPayload.class);

        } catch (CodecException e) {
            LOG.log(System.Logger.Level.WARNING, "Hata mesajı çözümlenemedi", e);
            throw new IllegalStateException("Hata mesajı çözümlenemedi", e);
        }

        LOG.log(System.Logger.Level.WARNING, "Sunucudan hata alındı: {0}", error.code());
        onErrorReceived.accept(error);
    }
}