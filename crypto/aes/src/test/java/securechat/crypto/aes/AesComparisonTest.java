package securechat.crypto.aes;

import org.junit.jupiter.api.Test;
import securechat.constant.NetworkConstants;
import securechat.crypto.AesCipher;
import securechat.crypto.aes.library.LibraryAesCipher;
import securechat.crypto.aes.manual.ManualAesCipher;

import java.nio.charset.StandardCharsets;
import java.util.Random;
import java.util.HexFormat;

import static org.junit.jupiter.api.Assertions.*;

class AesComparisonTest {

    private final AesCipher manual = new ManualAesCipher();
    private final AesCipher library = new LibraryAesCipher();

    private final byte[] key =
            new byte[NetworkConstants.AES_KEY_SIZE_BYTES];

    private final byte[] iv =
            new byte[NetworkConstants.AES_IV_SIZE_BYTES];

    @Test
    void shouldProduceSameCiphertext() throws Exception {

        byte[] plaintext =
                "Merhaba".getBytes(StandardCharsets.UTF_8);

        byte[] manualResult = manual.encrypt(plaintext, key, iv);
        byte[] libraryResult = library.encrypt(plaintext, key, iv);

        assertArrayEquals(manualResult, libraryResult);
    }

    @Test
    void shouldDecryptManualCiphertextWithLibrary() throws Exception {

        byte[] plaintext =
                "Merhaba".getBytes(StandardCharsets.UTF_8);

        byte[] ciphertext = manual.encrypt(plaintext, key, iv);
        byte[] decrypted = library.decrypt(ciphertext, key, iv);

        assertArrayEquals(plaintext, decrypted);
    }

    @Test
    void shouldDecryptLibraryCiphertextWithManual() throws Exception {

        byte[] plaintext =
                "Merhaba".getBytes(StandardCharsets.UTF_8);

        byte[] ciphertext = library.encrypt(plaintext, key, iv);
        byte[] decrypted = manual.decrypt(ciphertext, key, iv);

        assertArrayEquals(plaintext, decrypted);
    }

    @Test
    void shouldMatchForDifferentPlaintextLengths() throws Exception {

        int[] lengths = {0, 1, 15, 16, 17, 31, 32, 33, 64, 1024};

        Random random = new Random(42);

        for (int length : lengths) {

            byte[] plaintext = new byte[length];

            random.nextBytes(plaintext);
            random.nextBytes(key);
            random.nextBytes(iv);

            byte[] manualResult = manual.encrypt(plaintext, key, iv);
            byte[] libraryResult = library.encrypt(plaintext, key, iv);

            assertArrayEquals(
                    manualResult,
                    libraryResult,
                    "Ciphertext mismatch for length: " + length
            );

            assertArrayEquals(
                    plaintext,
                    manual.decrypt(manualResult, key, iv)
            );

            assertArrayEquals(
                    plaintext,
                    library.decrypt(libraryResult, key, iv)
            );
        }
    }

    @Test
    void shouldMatchKnownAnswer() throws Exception {

        byte[] plaintext = new byte[16];

        byte[] expected = HexFormat.of().parseHex(
                "0388dace60b6a392f328c2b971b2fe78" +
                        "ab6e47d42cec13bdf53a67b21257bddf"
        );

        assertArrayEquals(
                expected,
                manual.encrypt(plaintext, key, iv)
        );

        assertArrayEquals(
                expected,
                library.encrypt(plaintext, key, iv)
        );
    }

    @Test
    void shouldRejectModifiedAuthenticationTag() throws Exception {

        byte[] plaintext =
                "Merhaba".getBytes(StandardCharsets.UTF_8);

        byte[] ciphertext = library.encrypt(plaintext, key, iv);

        ciphertext[ciphertext.length - 1] ^= 1;

        assertThrows(SecurityException.class, () ->
                manual.decrypt(ciphertext, key, iv)
        );
    }
}