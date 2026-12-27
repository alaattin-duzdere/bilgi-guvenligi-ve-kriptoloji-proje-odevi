package securechat.crypto.kex;

import org.junit.jupiter.api.Test;
import securechat.constant.NetworkConstants;

import javax.crypto.interfaces.DHPublicKey;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.spec.X509EncodedKeySpec;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

class DhKeyExchangeTest {

    @Test
    void clientAndServerDeriveTheSameAes128KeyUsingDh2048() throws Exception {
        DhKeyExchange server = new DhKeyExchange();
        DhKeyExchange client = new DhKeyExchange();

        byte[] serverPublicKey = server.serverGeneratePublicKey();
        DHPublicKey dhPublicKey = (DHPublicKey) KeyFactory.getInstance("DH")
                .generatePublic(new X509EncodedKeySpec(serverPublicKey));
        assertEquals(2048, dhPublicKey.getParams().getP().bitLength());

        byte[] clientPublicKey = client.clientInitiate(serverPublicKey);
        byte[] serverKey = server.serverDeriveKey(clientPublicKey);
        byte[] clientKey = client.getClientSharedKey();

        assertEquals(NetworkConstants.AES_KEY_SIZE_BYTES, clientKey.length);
        assertArrayEquals(clientKey, serverKey);
    }

    @Test
    void rejectsMalformedPublicKeyAndEnforcesLifecycle() throws Exception {
        DhKeyExchange uninitialized = new DhKeyExchange();
        assertThrows(IllegalStateException.class, () -> uninitialized.serverDeriveKey(new byte[]{1}));
        assertThrows(IllegalStateException.class, uninitialized::getClientSharedKey);
        assertThrows(GeneralSecurityException.class, () -> uninitialized.clientInitiate(new byte[]{1, 2, 3}));

        DhKeyExchange server = new DhKeyExchange();
        DhKeyExchange client = new DhKeyExchange();
        byte[] pub = server.serverGeneratePublicKey();
        client.clientInitiate(pub);

        byte[] copy = client.getClientSharedKey();
        copy[0] ^= (byte) 0xff;
        assertFalse(Arrays.equals(copy, client.getClientSharedKey()));
    }
}
