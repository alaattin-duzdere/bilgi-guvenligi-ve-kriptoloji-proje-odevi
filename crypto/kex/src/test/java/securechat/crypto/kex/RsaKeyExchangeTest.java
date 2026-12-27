package securechat.crypto.kex;

import org.junit.jupiter.api.Test;
import securechat.constant.NetworkConstants;

import java.security.GeneralSecurityException;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RsaKeyExchangeTest {

    @Test
    void clientAndServerShareTheSameAes128Key() throws Exception {
        RsaKeyExchange server = new RsaKeyExchange();
        RsaKeyExchange client = new RsaKeyExchange();

        byte[] serverPublicKey = server.serverGeneratePublicKey();
        byte[] encryptedKey = client.clientInitiate(serverPublicKey);
        assertEquals(256, encryptedKey.length);

        byte[] serverKey = server.serverDeriveKey(encryptedKey);
        byte[] clientKey = client.getClientSharedKey();

        assertEquals(NetworkConstants.AES_KEY_SIZE_BYTES, clientKey.length);
        assertArrayEquals(clientKey, serverKey);
    }

    @Test
    void rejectsTamperedOaepCiphertext() throws Exception {
        RsaKeyExchange server = new RsaKeyExchange();
        RsaKeyExchange client = new RsaKeyExchange();

        byte[] serverPublicKey = server.serverGeneratePublicKey();
        byte[] encryptedKey = client.clientInitiate(serverPublicKey);
        encryptedKey[0] ^= 1;

        assertThrows(GeneralSecurityException.class, () -> server.serverDeriveKey(encryptedKey));
    }

    @Test
    void enforcesLifecycleAndDefensiveCopy() throws Exception {
        RsaKeyExchange uninitialized = new RsaKeyExchange();
        assertThrows(IllegalStateException.class, () -> uninitialized.serverDeriveKey(new byte[]{1}));
        assertThrows(IllegalStateException.class, uninitialized::getClientSharedKey);
        assertThrows(IllegalArgumentException.class, () -> uninitialized.clientInitiate(new byte[0]));

        RsaKeyExchange server = new RsaKeyExchange();
        byte[] pub = server.serverGeneratePublicKey();

        RsaKeyExchange firstClient = new RsaKeyExchange();
        firstClient.clientInitiate(pub);
        byte[] firstCopy = firstClient.getClientSharedKey();
        firstCopy[0] ^= (byte) 0xff;
        assertFalse(Arrays.equals(firstCopy, firstClient.getClientSharedKey()));

        RsaKeyExchange secondClient = new RsaKeyExchange();
        secondClient.clientInitiate(pub);
        assertFalse(Arrays.equals(firstClient.getClientSharedKey(), secondClient.getClientSharedKey()));
    }
}
