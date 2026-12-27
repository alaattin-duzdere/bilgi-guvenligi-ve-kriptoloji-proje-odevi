package securechat.crypto.kex;

import org.bouncycastle.jce.provider.BouncyCastleProvider;
import securechat.constant.NetworkConstants;
import securechat.crypto.KeyExchange;
import securechat.crypto.KeyExchangeMethod;

import javax.crypto.KEM;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PublicKey;
import java.security.Security;
import java.security.spec.X509EncodedKeySpec;
import java.util.Arrays;

public class KyberKeyExchange implements KeyExchange {

    private static final String ALGORITHM = "ML-KEM-768";

    static {
        if (Security.getProvider(BouncyCastleProvider.PROVIDER_NAME) == null) {
            Security.addProvider(new BouncyCastleProvider());
        }
    }

    private byte[] clientSharedKey;
    private KeyPair serverKeyPair;

    @Override
    public KeyExchangeMethod getMethod() {
        return KeyExchangeMethod.KYBER_768;
    }

    @Override
    public byte[] serverGeneratePublicKey() throws Exception {
        KeyPairGenerator keyGen = KeyPairGenerator.getInstance(ALGORITHM, BouncyCastleProvider.PROVIDER_NAME);
        this.serverKeyPair = keyGen.generateKeyPair();

        return this.serverKeyPair.getPublic().getEncoded();
    }

    @Override
    public byte[] clientInitiate(byte[] serverPublicKeyBytes) throws Exception {
        if (serverPublicKeyBytes == null || serverPublicKeyBytes.length == 0) {
            throw new IllegalArgumentException("Sunucu açık anahtarı boş olamaz");
        }

        KeyFactory keyFactory = KeyFactory.getInstance(ALGORITHM, BouncyCastleProvider.PROVIDER_NAME);
        X509EncodedKeySpec keySpec = new X509EncodedKeySpec(serverPublicKeyBytes);
        PublicKey serverPublicKey = keyFactory.generatePublic(keySpec);

        KEM kem = KEM.getInstance(ALGORITHM, BouncyCastleProvider.PROVIDER_NAME);
        KEM.Encapsulator encapsulator = kem.newEncapsulator(serverPublicKey);
        KEM.Encapsulated encapsulated = encapsulator.encapsulate();

        byte[] sharedSecret = encapsulated.key().getEncoded();
        this.clientSharedKey = Arrays.copyOf(sharedSecret, NetworkConstants.AES_KEY_SIZE_BYTES);
        Arrays.fill(sharedSecret, (byte) 0);

        return encapsulated.encapsulation();
    }

    @Override
    public byte[] serverDeriveKey(byte[] clientPayload) throws Exception {
        if (this.serverKeyPair == null) {
            throw new IllegalStateException("Sunucu anahtar çifti henüz üretilmedi");
        }
        if (clientPayload == null || clientPayload.length == 0) {
            throw new IllegalArgumentException("İstemci anahtar verisi boş olamaz");
        }

        KEM kem = KEM.getInstance(ALGORITHM, BouncyCastleProvider.PROVIDER_NAME);
        KEM.Decapsulator decapsulator = kem.newDecapsulator(this.serverKeyPair.getPrivate());

        byte[] sharedSecret = decapsulator.decapsulate(clientPayload).getEncoded();
        byte[] aesKey = Arrays.copyOf(sharedSecret, NetworkConstants.AES_KEY_SIZE_BYTES);
        Arrays.fill(sharedSecret, (byte) 0);

        return aesKey;
    }

    @Override
    public byte[] getClientSharedKey() {
        if (this.clientSharedKey == null) {
            throw new IllegalStateException("İstemci ortak anahtarı henüz oluşturulmadı");
        }
        return this.clientSharedKey.clone();
    }
}