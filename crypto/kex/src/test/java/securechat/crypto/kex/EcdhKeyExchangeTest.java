package securechat.crypto.kex;

import org.junit.jupiter.api.Test;
import securechat.constant.NetworkConstants;

import java.security.AlgorithmParameters;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.ECParameterSpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

class EcdhKeyExchangeTest {

    @Test
    void clientAndServerDeriveTheSameAes128KeyUsingP256() throws Exception {
        EcdhKeyExchange server = new EcdhKeyExchange();
        EcdhKeyExchange client = new EcdhKeyExchange();

        byte[] serverPublicKey = server.serverGeneratePublicKey();
        ECPublicKey ecPublicKey = (ECPublicKey) KeyFactory.getInstance("EC")
                .generatePublic(new X509EncodedKeySpec(serverPublicKey));
        AlgorithmParameters p256 = AlgorithmParameters.getInstance("EC");
        p256.init(new ECGenParameterSpec("secp256r1"));
        assertEquals(p256.getParameterSpec(ECParameterSpec.class).getCurve(),
                ecPublicKey.getParams().getCurve());

        byte[] clientPublicKey = client.clientInitiate(serverPublicKey);
        byte[] serverKey = server.serverDeriveKey(clientPublicKey);
        byte[] clientKey = client.getClientSharedKey();

        assertEquals(NetworkConstants.AES_KEY_SIZE_BYTES, clientKey.length);
        assertArrayEquals(clientKey, serverKey);
    }

    @Test
    void rejectsMalformedPublicKeyAndEnforcesLifecycle() throws Exception {
        EcdhKeyExchange uninitialized = new EcdhKeyExchange();
        assertThrows(IllegalStateException.class, () -> uninitialized.serverDeriveKey(new byte[]{1}));
        assertThrows(IllegalStateException.class, uninitialized::getClientSharedKey);
        assertThrows(GeneralSecurityException.class, () -> uninitialized.clientInitiate(new byte[]{1, 2, 3}));

        EcdhKeyExchange server = new EcdhKeyExchange();
        byte[] pub = server.serverGeneratePublicKey();

        EcdhKeyExchange firstClient = new EcdhKeyExchange();
        firstClient.clientInitiate(pub);
        byte[] copy = firstClient.getClientSharedKey();
        copy[0] ^= (byte) 0xff;
        assertFalse(Arrays.equals(copy, firstClient.getClientSharedKey()));

        EcdhKeyExchange secondClient = new EcdhKeyExchange();
        secondClient.clientInitiate(pub);
        assertFalse(Arrays.equals(firstClient.getClientSharedKey(), secondClient.getClientSharedKey()));
    }
}
