package securechat.channel;

import securechat.constant.NetworkConstants;
import securechat.crypto.AesCipher;
import securechat.crypto.CommunicationMode;
import securechat.protocol.Message;
import securechat.core.MessageChannel;

import java.io.IOException;
import java.security.SecureRandom;
import java.util.Optional;

/**
 * Bir MessageChannel'ı saran decorator: send'de payload'ı şifreler, receive'de çözer.
 * Zarf alanları açık kalır. Şifreli kanalda şifresiz mesaja izin verilmez (downgrade koruması).
 *
 * Thread-safety: send() her thread'den çağrılabilir. IV rastgele olduğu için sıra bağımlılığı yoktur;
 * AesCipher uygulaması da çağrı başına durum tutmalıdır (paylaşılan tek örnek kullanılır).
 */
public final class SecureMessageChannel implements MessageChannel {

    private static final int KEY_SIZE = 16;                               // AES-128
    private static final int IV_SIZE = NetworkConstants.AES_IV_SIZE_BYTES;
    private static final byte[] EMPTY = new byte[0];

    private final MessageChannel delegate;
    private final byte[] key;
    private final AesCipher cipher;
    private final SecureRandom random;

    public SecureMessageChannel(MessageChannel delegate, byte[] key, AesCipher cipher, SecureRandom random) {
        if (key == null || key.length != KEY_SIZE) {
            throw new IllegalArgumentException("AES-128 anahtarı 16 bayt olmalı");
        }
        this.delegate = delegate;
        this.key = key.clone();
        this.cipher = cipher;
        this.random = random;
    }

    @Override
    public String connectionId() {
        return delegate.connectionId();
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
            throw new ChannelSecurityException("Güvenli kanalda şifresiz veya IV'siz mesaj reddedildi");
        }

        try {
            message.setPayload(cipher.decrypt(encrypted, key, iv));
        } catch (Exception e) {
            throw new ChannelSecurityException("Mesaj doğrulanamadı veya çözülemedi", e);
        }
        message.setIv(null);                         // handler'lar düz mesaj görür, sifreli zarf alanları yok
        return Optional.of(message);
    }

    @Override
    public void send(Message message) throws IOException {
        byte[] iv = new byte[IV_SIZE];
        random.nextBytes(iv);

        byte[] plain = message.getPayload() == null ? EMPTY : message.getPayload();
        byte[] encrypted;
        try {
            encrypted = cipher.encrypt(plain, key, iv);
        } catch (Exception e) {
            throw new IOException("Şifreleme hatası", e);
        }

        Message out = message.copy();                // orijinali değiştirme: router aynı nesneyi paylaşıyor
        out.setMode(CommunicationMode.SECURE);       // downgrade koruması: şifreli kanalda şifresiz mesaj gönderilemez
        out.setIv(iv);
        out.setPayload(encrypted);
        delegate.send(out);
    }

    @Override
    public boolean isOpen() {
        return delegate.isOpen();
    }

    @Override
    public void close() {
        delegate.close();
    }
}
