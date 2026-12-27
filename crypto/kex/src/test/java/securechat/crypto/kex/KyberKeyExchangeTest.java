package securechat.crypto.kex;

import org.junit.jupiter.api.Test;
import securechat.constant.NetworkConstants;

import javax.crypto.DecapsulateException;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

class KyberKeyExchangeTest {

    @Test
    void clientAndServerDeriveTheSameAes128KeyUsingMlKem768() throws Exception {
        KyberKeyExchange server = new KyberKeyExchange();
        KyberKeyExchange client = new KyberKeyExchange();

        byte[] serverPublicKey = server.serverGeneratePublicKey();
        byte[] encapsulation = client.clientInitiate(serverPublicKey);
        assertEquals(1088, encapsulation.length);

        byte[] serverKey = server.serverDeriveKey(encapsulation);
        byte[] clientKey = client.getClientSharedKey();

        assertEquals(NetworkConstants.AES_KEY_SIZE_BYTES, clientKey.length);
        assertArrayEquals(clientKey, serverKey);
    }

    @Test
    void tamperedEncapsulationTriggersImplicitRejectionAndInvalidSizeFails() throws Exception {
        KyberKeyExchange server = new KyberKeyExchange();
        KyberKeyExchange client = new KyberKeyExchange();

        byte[] serverPublicKey = server.serverGeneratePublicKey();
        byte[] encapsulation = client.clientInitiate(serverPublicKey);
        encapsulation[0] ^= 1;

        byte[] serverKey = server.serverDeriveKey(encapsulation);
        assertEquals(NetworkConstants.AES_KEY_SIZE_BYTES, serverKey.length);
        assertFalse(Arrays.equals(client.getClientSharedKey(), serverKey));

        assertThrows(DecapsulateException.class, () -> server.serverDeriveKey(new byte[32]));
    }

    @Test
    void enforcesLifecycleAndDefensiveCopy() throws Exception {
        KyberKeyExchange uninitialized = new KyberKeyExchange();
        assertThrows(IllegalStateException.class, () -> uninitialized.serverDeriveKey(new byte[]{1}));
        assertThrows(IllegalStateException.class, uninitialized::getClientSharedKey);
        assertThrows(IllegalArgumentException.class, () -> uninitialized.clientInitiate(new byte[0]));

        KyberKeyExchange server = new KyberKeyExchange();
        KyberKeyExchange client = new KyberKeyExchange();
        byte[] pub = server.serverGeneratePublicKey();
        client.clientInitiate(pub);

        byte[] copy = client.getClientSharedKey();
        copy[0] ^= (byte) 0xff;
        assertFalse(Arrays.equals(copy, client.getClientSharedKey()));
    }
}
