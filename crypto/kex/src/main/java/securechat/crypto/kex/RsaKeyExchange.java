package securechat.crypto.kex;

import securechat.constant.NetworkConstants;
import securechat.crypto.KeyExchange;
import securechat.crypto.KeyExchangeMethod;

import javax.crypto.Cipher;
import javax.crypto.spec.OAEPParameterSpec;
import javax.crypto.spec.PSource;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.spec.MGF1ParameterSpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Arrays;

public class RsaKeyExchange implements KeyExchange {

    private static final int KEY_SIZE_BITS = 2048;
    private static final String TRANSFORMATION = "RSA/ECB/OAEPPadding";
    private static final OAEPParameterSpec OAEP_SPEC = new OAEPParameterSpec(
            "SHA-256",
            "MGF1",
            MGF1ParameterSpec.SHA256,
            PSource.PSpecified.DEFAULT
    );
    private static final SecureRandom RANDOM = new SecureRandom();

    private byte[] clientSharedKey;
    private KeyPair serverKeyPair;

    @Override
    public KeyExchangeMethod getMethod() {
        return KeyExchangeMethod.RSA_2048;
    }

    @Override
    public byte[] serverGeneratePublicKey() throws Exception {
        KeyPairGenerator keyGen = KeyPairGenerator.getInstance("RSA");
        keyGen.initialize(KEY_SIZE_BITS, RANDOM);
        this.serverKeyPair = keyGen.generateKeyPair();

        return this.serverKeyPair.getPublic().getEncoded();
    }

    @Override
    public byte[] clientInitiate(byte[] serverPublicKeyBytes) throws Exception {
        if (serverPublicKeyBytes == null || serverPublicKeyBytes.length == 0) {
            throw new IllegalArgumentException("Sunucu açık anahtarı boş olamaz");
        }

        KeyFactory keyFactory = KeyFactory.getInstance("RSA");
        X509EncodedKeySpec keySpec = new X509EncodedKeySpec(serverPublicKeyBytes);
        PublicKey serverPublicKey = keyFactory.generatePublic(keySpec);

        byte[] generatedKey = new byte[NetworkConstants.AES_KEY_SIZE_BYTES];
        RANDOM.nextBytes(generatedKey);

        Cipher cipher = Cipher.getInstance(TRANSFORMATION);
        cipher.init(Cipher.ENCRYPT_MODE, serverPublicKey, OAEP_SPEC);
        byte[] encryptedKey = cipher.doFinal(generatedKey);

        this.clientSharedKey = generatedKey;
        return encryptedKey;
    }

    @Override
    public byte[] serverDeriveKey(byte[] clientPayload) throws Exception {
        if (this.serverKeyPair == null) {
            throw new IllegalStateException("Sunucu anahtar çifti henüz üretilmedi");
        }
        if (clientPayload == null || clientPayload.length == 0) {
            throw new IllegalArgumentException("İstemci anahtar verisi boş olamaz");
        }

        Cipher cipher = Cipher.getInstance(TRANSFORMATION);
        cipher.init(Cipher.DECRYPT_MODE, this.serverKeyPair.getPrivate(), OAEP_SPEC);
        byte[] derivedKey = cipher.doFinal(clientPayload);

        if (derivedKey.length != NetworkConstants.AES_KEY_SIZE_BYTES) {
            Arrays.fill(derivedKey, (byte) 0);
            throw new IllegalArgumentException("Çözülen AES anahtarı 16 bayt olmalı");
        }
        return derivedKey;
    }

    @Override
    public byte[] getClientSharedKey() {
        if (this.clientSharedKey == null) {
            throw new IllegalStateException("İstemci ortak anahtarı henüz oluşturulmadı");
        }
        return this.clientSharedKey.clone();
    }
}