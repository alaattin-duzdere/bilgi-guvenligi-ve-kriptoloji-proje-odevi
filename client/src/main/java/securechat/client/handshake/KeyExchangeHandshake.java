package securechat.client.handshake;

import securechat.client.channel.MessageChannel;
import securechat.client.channel.SecureMessageChannel;
import securechat.crypto.AesCipher;
import securechat.crypto.KeyExchange;
import securechat.crypto.KeyExchangeMethod;
import securechat.crypto.CommunicationMode;
import securechat.protocol.Identities;
import securechat.protocol.Message;
import securechat.protocol.MessageType;
import java.io.EOFException;

import java.io.IOException;
import java.security.SecureRandom;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

public final class KeyExchangeHandshake implements ClientHandshake {

    private static final int MAX_KEX_PAYLOAD = 16 * 1024;

    private final Map<KeyExchangeMethod, Supplier<KeyExchange>> factories;
    private final AesCipher cipher;
    private final SecureRandom random;

    public KeyExchangeHandshake(
            Map<KeyExchangeMethod, Supplier<KeyExchange>> factories,
            AesCipher cipher,
            SecureRandom random
    ) {
        this.factories = Map.copyOf(factories);
        this.cipher = Objects.requireNonNull(cipher);
        this.random = Objects.requireNonNull(random);
    }


    @Override
    public MessageChannel perform(
            MessageChannel channel,
            KeyExchangeMethod kexMethod
    ) throws IOException {

        KeyExchange kex = createKeyExchange(kexMethod);

        Message init = awaitInit(channel, kexMethod);

        String clientId = init.getReceiverId();

        byte[] response = initiateKeyExchange(
                kex,
                init.getPayload()
        );

        byte[] key = extractSharedKey(kex);

        sendResponse(
                channel,
                kexMethod,
                clientId,
                response
        );

        awaitComplete(
                channel,
                kexMethod,
                clientId
        );

        return new SecureMessageChannel(
                channel,
                key,
                cipher,
                random
        );
    }


    private KeyExchange createKeyExchange(
            KeyExchangeMethod method
    ) throws IOException {

        Supplier<KeyExchange> factory =
                method == null ? null : factories.get(method);

        if (factory == null) {
            throw new IOException(
                    "Desteklenmeyen anahtar değişim yöntemi: " + method
            );
        }

        KeyExchange kex = factory.get();

        if (kex.getMethod() != method) {
            throw new IllegalStateException(
                    "Fabrika yanlış anahtar değişim yöntemi üretti"
            );
        }

        return kex;
    }


    private Message awaitInit(
            MessageChannel channel,
            KeyExchangeMethod method
    ) throws IOException {

        Message message = channel.receive()
                .orElseThrow(() -> new EOFException(
                        "Anahtar değişimi sırasında bağlantı kapatıldı"
                ));

        if (message.getType() != MessageType.KEY_EXCHANGE_INIT) {
            throw new IOException(
                    "Beklenmeyen mesaj türü: " + message.getType()
            );
        }

        if (message.getMode() != CommunicationMode.SECURE) {
            throw new IOException("Geçersiz iletişim modu");
        }

        if (!Identities.SERVER.equals(message.getSenderId())) {
            throw new IOException("Geçersiz sunucu kimliği");
        }

        if (message.getKexMethod() != method) {
            throw new IOException("Anahtar değişim yöntemleri eşleşmiyor");
        }

        if (message.getReceiverId() == null ||
                message.getReceiverId().isBlank()) {
            throw new IOException("Geçersiz istemci kimliği");
        }

        byte[] payload = message.getPayload();

        if (payload == null ||
                payload.length == 0 ||
                payload.length > MAX_KEX_PAYLOAD) {
            throw new IOException("Geçersiz anahtar verisi");
        }

        return message;
    }

    private byte[] initiateKeyExchange(
            KeyExchange kex,
            byte[] serverPublicKey
    ) throws IOException {

        byte[] response;

        try {
            response = kex.clientInitiate(serverPublicKey);
        } catch (Exception e) {
            throw new IOException("Anahtar değişimi başarısız", e);
        }

        if (response == null ||
                response.length == 0 ||
                response.length > MAX_KEX_PAYLOAD) {
            throw new IOException("Geçersiz anahtar değişimi yanıtı");
        }

        return response;
    }

    private void sendResponse(
            MessageChannel channel,
            KeyExchangeMethod method,
            String clientId,
            byte[] payload
    ) throws IOException {

        Message response = new Message(
                MessageType.KEY_EXCHANGE_RESPONSE,
                CommunicationMode.SECURE,
                clientId,
                Identities.SERVER,
                payload
        );

        response.setKexMethod(method);

        channel.send(response);
    }

    private byte[] extractSharedKey(
            KeyExchange kex
    ) throws IOException {

        byte[] key = kex.getClientSharedKey();

        if (key == null || key.length != 16) {
            throw new IOException("Geçersiz AES-128 oturum anahtarı");
        }

        return key;
    }

    private void awaitComplete(
            MessageChannel channel,
            KeyExchangeMethod method,
            String clientId
    ) throws IOException {

        Message message = channel.receive()
                .orElseThrow(() -> new EOFException(
                        "Anahtar değişimi tamamlanmadan bağlantı kapatıldı"
                ));

        if (message.getType() != MessageType.KEY_EXCHANGE_COMPLETE) {
            throw new IOException(
                    "Beklenmeyen mesaj türü: " + message.getType()
            );
        }

        if (message.getMode() != CommunicationMode.SECURE) {
            throw new IOException("Geçersiz iletişim modu");
        }

        if (!Identities.SERVER.equals(message.getSenderId())) {
            throw new IOException("Geçersiz sunucu kimliği");
        }

        if (message.getKexMethod() != method) {
            throw new IOException("Anahtar değişim yöntemleri eşleşmiyor");
        }

        if (!clientId.equals(message.getReceiverId())) {
            throw new IOException("İstemci kimlikleri eşleşmiyor");
        }

        if (message.getPayload() == null ||
                message.getPayload().length != 0) {
            throw new IOException("Geçersiz COMPLETE mesajı");
        }
    }
}