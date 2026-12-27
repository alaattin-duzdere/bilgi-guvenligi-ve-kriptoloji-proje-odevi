package securechat.client.handshake;

import org.junit.jupiter.api.Test;
import securechat.client.channel.MessageChannel;
import securechat.client.channel.SecureMessageChannel;
import securechat.crypto.KeyExchangeMethod;
import securechat.crypto.CommunicationMode;
import securechat.crypto.aes.library.LibraryAesCipher;
import securechat.crypto.kex.EcdhKeyExchange;
import securechat.protocol.Identities;
import securechat.protocol.Message;
import securechat.protocol.MessageType;

import java.io.EOFException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.ArrayDeque;
import java.util.Map;
import java.util.Optional;
import java.util.Queue;

import static org.junit.jupiter.api.Assertions.*;

class KeyExchangeHandshakeTest {

    private static final KeyExchangeMethod METHOD =
            KeyExchangeMethod.ECDH;

    private static final String CLIENT_ID = "C1";

    private final LibraryAesCipher cipher =
            new LibraryAesCipher();

    private ClientHandshake createHandshake() {
        return new KeyExchangeHandshake(
                Map.of(METHOD, EcdhKeyExchange::new),
                cipher,
                new SecureRandom()
        );
    }

    private Message createMessage(
            MessageType type,
            byte[] payload
    ) {
        Message message = new Message(
                type,
                CommunicationMode.SECURE,
                Identities.SERVER,
                CLIENT_ID,
                payload
        );

        message.setKexMethod(METHOD);

        return message;
    }

    @Test
    void shouldCompleteEcdhHandshake() throws Exception {

        EcdhKeyExchange serverKex = new EcdhKeyExchange();

        TestMessageChannel channel = new TestMessageChannel();

        channel.incomingMessages.add(createMessage(
                MessageType.KEY_EXCHANGE_INIT,
                serverKex.serverGeneratePublicKey()
        ));

        channel.incomingMessages.add(createMessage(
                MessageType.KEY_EXCHANGE_COMPLETE,
                new byte[0]
        ));

        MessageChannel result =
                createHandshake().perform(channel, METHOD);

        assertInstanceOf(SecureMessageChannel.class, result);

        assertEquals(1, channel.sentMessages.size());

        Message response = channel.sentMessages.remove();

        assertEquals(
                MessageType.KEY_EXCHANGE_RESPONSE,
                response.getType()
        );

        assertEquals(CommunicationMode.SECURE, response.getMode());
        assertEquals(METHOD, response.getKexMethod());
        assertEquals(CLIENT_ID, response.getSenderId());
        assertEquals(Identities.SERVER, response.getReceiverId());

        byte[] serverKey =
                serverKex.serverDeriveKey(response.getPayload());

        assertEquals(16, serverKey.length);
        assertTrue(channel.incomingMessages.isEmpty());

        // İstemcinin şifrelediği mesajı sunucu anahtarıyla çöz.

        byte[] plaintext =
                "Merhaba".getBytes(StandardCharsets.UTF_8);

        Message text = new Message(
                MessageType.TEXT_MESSAGE,
                CommunicationMode.SECURE,
                CLIENT_ID,
                "C2",
                plaintext
        );

        result.send(text);

        Message encrypted = channel.sentMessages.remove();

        assertNotNull(encrypted.getIv());

        byte[] decrypted = cipher.decrypt(
                encrypted.getPayload(),
                serverKey,
                encrypted.getIv()
        );

        assertArrayEquals(plaintext, decrypted);

        // Sunucu anahtarıyla şifrelenen mesajı istemcide çöz.

        byte[] iv = new byte[encrypted.getIv().length];
        new SecureRandom().nextBytes(iv);

        Message incoming = new Message(
                MessageType.TEXT_MESSAGE,
                CommunicationMode.SECURE,
                "C2",
                CLIENT_ID,
                cipher.encrypt(plaintext, serverKey, iv)
        );

        incoming.setIv(iv);

        channel.incomingMessages.add(incoming);

        Message received = result.receive().orElseThrow();

        assertArrayEquals(plaintext, received.getPayload());
    }

    @Test
    void shouldRejectUnsupportedMethod() {

        TestMessageChannel channel = new TestMessageChannel();

        assertThrows(IOException.class, () ->
                createHandshake().perform(
                        channel,
                        KeyExchangeMethod.RSA_2048
                )
        );

        assertTrue(channel.sentMessages.isEmpty());
    }

    @Test
    void shouldRejectNullMethod() {

        TestMessageChannel channel = new TestMessageChannel();

        assertThrows(IOException.class, () ->
                createHandshake().perform(channel, null)
        );
    }

    @Test
    void shouldRejectUnexpectedInitMessage() {

        TestMessageChannel channel = new TestMessageChannel();

        channel.incomingMessages.add(createMessage(
                MessageType.TEXT_MESSAGE,
                new byte[]{1}
        ));

        assertThrows(IOException.class, () ->
                createHandshake().perform(channel, METHOD)
        );

        assertTrue(channel.sentMessages.isEmpty());
    }

    @Test
    void shouldRejectMismatchedMethod() {

        TestMessageChannel channel = new TestMessageChannel();

        Message init = createMessage(
                MessageType.KEY_EXCHANGE_INIT,
                new byte[]{1}
        );

        init.setKexMethod(KeyExchangeMethod.RSA_2048);

        channel.incomingMessages.add(init);

        assertThrows(IOException.class, () ->
                createHandshake().perform(channel, METHOD)
        );

        assertTrue(channel.sentMessages.isEmpty());
    }

    @Test
    void shouldRejectEmptyInitPayload() {

        TestMessageChannel channel = new TestMessageChannel();

        channel.incomingMessages.add(createMessage(
                MessageType.KEY_EXCHANGE_INIT,
                new byte[0]
        ));

        assertThrows(IOException.class, () ->
                createHandshake().perform(channel, METHOD)
        );

        assertTrue(channel.sentMessages.isEmpty());
    }

    @Test
    void shouldRejectInvalidCompleteMessage() throws Exception {

        EcdhKeyExchange serverKex = new EcdhKeyExchange();

        TestMessageChannel channel = new TestMessageChannel();

        channel.incomingMessages.add(createMessage(
                MessageType.KEY_EXCHANGE_INIT,
                serverKex.serverGeneratePublicKey()
        ));

        channel.incomingMessages.add(createMessage(
                MessageType.KEY_EXCHANGE_COMPLETE,
                new byte[]{1}
        ));

        assertThrows(IOException.class, () ->
                createHandshake().perform(channel, METHOD)
        );
    }

    @Test
    void shouldRejectConnectionClosedBeforeInit() {

        TestMessageChannel channel = new TestMessageChannel();

        assertThrows(EOFException.class, () ->
                createHandshake().perform(channel, METHOD)
        );
    }

    @Test
    void shouldRejectConnectionClosedBeforeComplete()
            throws Exception {

        EcdhKeyExchange serverKex = new EcdhKeyExchange();

        TestMessageChannel channel = new TestMessageChannel();

        channel.incomingMessages.add(createMessage(
                MessageType.KEY_EXCHANGE_INIT,
                serverKex.serverGeneratePublicKey()
        ));

        assertThrows(EOFException.class, () ->
                createHandshake().perform(channel, METHOD)
        );
    }

    private static class TestMessageChannel
            implements MessageChannel {

        private final Queue<Message> incomingMessages =
                new ArrayDeque<>();

        private final Queue<Message> sentMessages =
                new ArrayDeque<>();

        private boolean open = true;

        @Override
        public void send(Message message) {
            sentMessages.add(message);
        }

        @Override
        public Optional<Message> receive() {
            return Optional.ofNullable(incomingMessages.poll());
        }

        @Override
        public boolean isOpen() {
            return open;
        }

        @Override
        public void close() {
            open = false;
        }
    }
}