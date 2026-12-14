package securechat.client.channel;

import securechat.constant.NetworkConstants;
import securechat.crypto.AesCipher;
import securechat.crypto.CommunicationMode;
import securechat.protocol.Message;

import java.io.IOException;
import java.security.SecureRandom;
import java.util.Objects;
import java.util.Optional;

public final class SecureMessageChannel implements MessageChannel {

    private final MessageChannel delegate;
    private final byte[] key;
    private final AesCipher cipher;
    private final SecureRandom random;

    private static final int IV_SIZE = NetworkConstants.AES_IV_SIZE_BYTES;
    private static final byte[] EMPTY = new byte[0];

    public SecureMessageChannel(
            MessageChannel delegate,
            byte[] key,
            AesCipher cipher,
            SecureRandom random
    ) {
        this.delegate = Objects.requireNonNull(delegate);
        this.cipher = Objects.requireNonNull(cipher);
        this.random = Objects.requireNonNull(random);

        Objects.requireNonNull(key);

        if (key.length != 16) {
            throw new IllegalArgumentException(
                    "AES-128 anahtarı 16 bayt olmalıdır"
            );
        }

        this.key = key.clone();
    }

    @Override
    public boolean isOpen() {
        return delegate.isOpen();
    }

    @Override
    public void close() throws IOException {
        delegate.close();
    }

    @Override
    public void send(Message message) throws IOException {
        byte[] iv = new byte[IV_SIZE];
        random.nextBytes(iv);

        byte[] plain = message.getPayload() == null
                ? EMPTY
                : message.getPayload();

        byte[] encrypted;

        try {
            encrypted = cipher.encrypt(plain, key, iv);
        } catch (Exception e) {
            throw new IOException("Şifreleme hatası", e);
        }

        Message out = message.copy();
        out.setMode(CommunicationMode.SECURE);
        out.setIv(iv);
        out.setPayload(encrypted);

        delegate.send(out);
    }

    @Override
    public Optional<Message> receive() throws IOException {
        Optional<Message> raw = delegate.receive();

        if (raw.isEmpty()) {
            return Optional.empty();
        }

        Message message = raw.get();

        byte[] iv = message.getIv();
        byte[] encrypted = message.getPayload();

        if (iv == null || iv.length != IV_SIZE || encrypted == null) {
            throw new IOException(
                    "Güvenli kanalda geçersiz veya şifresiz mesaj alındı"
            );
        }

        try {
            message.setPayload(cipher.decrypt(encrypted, key, iv));
        } catch (Exception e) {
            throw new IOException("Mesaj doğrulanamadı veya çözülemedi", e);
        }

        message.setIv(null);

        return Optional.of(message);
    }
}