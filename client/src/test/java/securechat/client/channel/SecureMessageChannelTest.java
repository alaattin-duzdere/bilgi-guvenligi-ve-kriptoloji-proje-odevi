package securechat.client.channel;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import securechat.constant.NetworkConstants;
import securechat.crypto.aes.library.LibraryAesCipher;
import securechat.crypto.AesCipher;
import securechat.crypto.CommunicationMode;
import securechat.protocol.Message;
import securechat.protocol.MessageType;

import java.io.IOException;
import java.security.SecureRandom;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class SecureMessageChannelTest {

    private byte[] key;
    private AesCipher cipher;
    private TestMessageChannel delegate;
    private SecureMessageChannel channel;

    @BeforeEach
    void setUp() {
        key = new byte[16];
        new SecureRandom().nextBytes(key);

        cipher = new LibraryAesCipher();
        delegate = new TestMessageChannel();

        channel = new SecureMessageChannel(
                delegate,
                key,
                cipher,
                new SecureRandom()
        );
    }

    @Test
    void shouldEncryptOutgoingMessage() throws Exception {
        byte[] payload = "Test mesajı".getBytes(StandardCharsets.UTF_8);

        Message message = new Message(
                MessageType.TEXT_MESSAGE    ,
                CommunicationMode.SECURE,
                "client-1",
                "client-2",
                payload
        );

        channel.send(message);

        Message sent = delegate.sentMessage;

        assertNotNull(sent);
        assertNotNull(sent.getIv());

        assertEquals(CommunicationMode.SECURE, sent.getMode());

        assertFalse(java.util.Arrays.equals(payload, sent.getPayload()));

        byte[] decrypted = cipher.decrypt(
                sent.getPayload(),
                key,
                sent.getIv()
        );

        assertArrayEquals(payload, decrypted);
        assertArrayEquals(payload, message.getPayload());
        assertNull(message.getIv());
        assertNotSame(message, sent);
    }

    @Test
    void shouldDecryptIncomingMessage() throws Exception {
        byte[] payload = "Test mesajı".getBytes(StandardCharsets.UTF_8);

        byte[] iv = new byte[NetworkConstants.AES_IV_SIZE_BYTES];
        new SecureRandom().nextBytes(iv);

        byte[] encrypted = cipher.encrypt(payload, key, iv);

        Message message = new Message(
                MessageType.TEXT_MESSAGE,
                CommunicationMode.SECURE,
                "client-2",
                "client-1",
                encrypted
        );

        message.setIv(iv);
        delegate.incomingMessage = message;

        Message received = channel.receive().orElseThrow();

        assertArrayEquals(payload, received.getPayload());
        assertNull(received.getIv());
    }

    @Test
    void shouldRejectUnencryptedMessage() {
        byte[] payload = "Şifresiz mesaj".getBytes(StandardCharsets.UTF_8);

        delegate.incomingMessage = new Message(
                MessageType.TEXT_MESSAGE,
                CommunicationMode.INSECURE,
                "client-2",
                "client-1",
                payload
        );

        assertThrows(IOException.class, () -> channel.receive());
    }

    @Test
    void shouldRejectTamperedMessage() throws Exception {
        byte[] payload = "Test mesajı".getBytes(StandardCharsets.UTF_8);

        byte[] iv = new byte[NetworkConstants.AES_IV_SIZE_BYTES];
        new SecureRandom().nextBytes(iv);

        byte[] encrypted = cipher.encrypt(payload, key, iv);

        encrypted[0] ^= 1;

        Message message = new Message(
                MessageType.TEXT_MESSAGE,
                CommunicationMode.SECURE,
                "client-2",
                "client-1",
                encrypted
        );

        message.setIv(iv);
        delegate.incomingMessage = message;

        assertThrows(IOException.class, () -> channel.receive());
    }


    @Test
    void shouldCloseDelegateChannel() throws IOException {
        assertTrue(channel.isOpen());

        channel.close();

        assertFalse(delegate.isOpen());
        assertFalse(channel.isOpen());
    }

    @Test
    void shouldReturnEmptyWhenNoMessageReceived() throws IOException {
        assertTrue(channel.receive().isEmpty());
    }

    private static final class TestMessageChannel
            implements MessageChannel {

        private Message sentMessage;
        private Message incomingMessage;
        private boolean open = true;

        @Override
        public void send(Message message) {
            sentMessage = message;
        }

        @Override
        public Optional<Message> receive() {
            return Optional.ofNullable(incomingMessage);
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