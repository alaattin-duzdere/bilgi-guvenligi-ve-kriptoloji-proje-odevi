package securechat.crypto.kex;

import securechat.constant.NetworkConstants;
import securechat.crypto.KeyExchange;
import securechat.crypto.KeyExchangeMethod;

import javax.crypto.KeyAgreement;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.PublicKey;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Arrays;

public class EcdhKeyExchange implements KeyExchange {

    private static final String CURVE_NAME = "secp256r1";

    private byte[] clientSharedKey;
    private KeyPair serverKeyPair;

    @Override
    public KeyExchangeMethod getMethod() {
        return KeyExchangeMethod.ECDH;
    }

    @Override
    public byte[] serverGeneratePublicKey() throws Exception {
        KeyPairGenerator keyGen = KeyPairGenerator.getInstance("EC");
        keyGen.initialize(new ECGenParameterSpec(CURVE_NAME));
        this.serverKeyPair = keyGen.generateKeyPair();

        return this.serverKeyPair.getPublic().getEncoded();
    }

    @Override
    public byte[] clientInitiate(byte[] serverPublicKeyBytes) throws Exception {
        if (serverPublicKeyBytes == null || serverPublicKeyBytes.length == 0) {
            throw new IllegalArgumentException("Sunucu açık anahtarı boş olamaz");
        }

        KeyFactory keyFactory = KeyFactory.getInstance("EC");
        X509EncodedKeySpec x509KeySpec = new X509EncodedKeySpec(serverPublicKeyBytes);
        PublicKey serverPublicKey = keyFactory.generatePublic(x509KeySpec);

        KeyPairGenerator clientKeyGen = KeyPairGenerator.getInstance("EC");
        clientKeyGen.initialize(new ECGenParameterSpec(CURVE_NAME));
        KeyPair clientKeyPair = clientKeyGen.generateKeyPair();

        KeyAgreement keyAgreement = KeyAgreement.getInstance("ECDH");
        keyAgreement.init(clientKeyPair.getPrivate());
        keyAgreement.doPhase(serverPublicKey, true);

        byte[] sharedSecret = keyAgreement.generateSecret();
        this.clientSharedKey = deriveAesKey(sharedSecret);

        return clientKeyPair.getPublic().getEncoded();
    }

    @Override
    public byte[] serverDeriveKey(byte[] clientPayload) throws Exception {
        if (this.serverKeyPair == null) {
            throw new IllegalStateException("Sunucu anahtar çifti henüz üretilmedi");
        }
        if (clientPayload == null || clientPayload.length == 0) {
            throw new IllegalArgumentException("İstemci anahtar verisi boş olamaz");
        }

        KeyFactory keyFactory = KeyFactory.getInstance("EC");
        X509EncodedKeySpec x509KeySpec = new X509EncodedKeySpec(clientPayload);
        PublicKey clientPublicKey = keyFactory.generatePublic(x509KeySpec);

        KeyAgreement keyAgreement = KeyAgreement.getInstance("ECDH");
        keyAgreement.init(this.serverKeyPair.getPrivate());
        keyAgreement.doPhase(clientPublicKey, true);

        byte[] sharedSecret = keyAgreement.generateSecret();
        return deriveAesKey(sharedSecret);
    }

    @Override
    public byte[] getClientSharedKey() {
        if (this.clientSharedKey == null) {
            throw new IllegalStateException("İstemci ortak anahtarı henüz oluşturulmadı");
        }
        return this.clientSharedKey.clone();
    }

    private static byte[] deriveAesKey(byte[] sharedSecret) throws NoSuchAlgorithmException {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(sharedSecret);
            byte[] aesKey = Arrays.copyOf(digest, NetworkConstants.AES_KEY_SIZE_BYTES);
            Arrays.fill(digest, (byte) 0);
            return aesKey;
        } finally {
            Arrays.fill(sharedSecret, (byte) 0);
        }
    }
}