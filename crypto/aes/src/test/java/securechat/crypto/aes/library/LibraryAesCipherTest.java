package securechat.crypto.aes.library;

import org.junit.jupiter.api.Test;
import securechat.constant.NetworkConstants;
import securechat.crypto.AesCipher;

import javax.crypto.AEADBadTagException;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

class LibraryAesCipherTest {

    private final AesCipher cipher = new LibraryAesCipher();

    private final byte[] key =
            new byte[NetworkConstants.AES_KEY_SIZE_BYTES];

    private final byte[] iv =
            new byte[NetworkConstants.AES_IV_SIZE_BYTES];

    @Test
    void shouldEncryptAndDecrypt() throws Exception {

        byte[] plaintext =
                "Merhaba".getBytes(StandardCharsets.UTF_8);

        byte[] ciphertext = cipher.encrypt(plaintext, key, iv);
        byte[] decrypted = cipher.decrypt(ciphertext, key, iv);

        assertArrayEquals(plaintext, decrypted);
    }

    @Test
    void shouldProduceCorrectCiphertextLength() throws Exception {

        byte[] plaintext =
                "Merhaba".getBytes(StandardCharsets.UTF_8);

        byte[] ciphertext = cipher.encrypt(plaintext, key, iv);

        assertEquals(
                plaintext.length + NetworkConstants.AES_TAG_SIZE_BYTES,
                ciphertext.length
        );
    }

    @Test
    void shouldRejectInvalidKeySize() {

        byte[] invalidKey = new byte[32];

        assertThrows(IllegalArgumentException.class, () ->
                cipher.encrypt(new byte[16], invalidKey, iv)
        );
    }

    @Test
    void shouldRejectInvalidIvSize() {

        byte[] invalidIv = new byte[8];

        assertThrows(IllegalArgumentException.class, () ->
                cipher.encrypt(new byte[16], key, invalidIv)
        );
    }

    @Test
    void shouldRejectModifiedCiphertext() throws Exception {

        byte[] plaintext =
                "Merhaba".getBytes(StandardCharsets.UTF_8);

        byte[] ciphertext = cipher.encrypt(plaintext, key, iv);

        ciphertext[0] ^= 1;

        assertThrows(AEADBadTagException.class, () ->
                cipher.decrypt(ciphertext, key, iv)
        );
    }

    @Test
    void shouldEncryptAndDecryptEmptyPlaintext() throws Exception {

        byte[] plaintext = new byte[0];

        byte[] ciphertext = cipher.encrypt(plaintext, key, iv);
        byte[] decrypted = cipher.decrypt(ciphertext, key, iv);

        assertArrayEquals(plaintext, decrypted);

        assertEquals(
                NetworkConstants.AES_TAG_SIZE_BYTES,
                ciphertext.length
        );
    }
}