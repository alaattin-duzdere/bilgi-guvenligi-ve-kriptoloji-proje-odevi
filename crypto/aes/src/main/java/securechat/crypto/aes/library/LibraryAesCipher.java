package securechat.crypto.aes.library;

import securechat.constant.NetworkConstants;
import securechat.crypto.AesCipher;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

public final class LibraryAesCipher implements AesCipher {

    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int TAG_SIZE_BITS = NetworkConstants.AES_TAG_SIZE_BYTES * Byte.SIZE;

    @Override
    public byte[] encrypt(byte[] plaintext, byte[] key, byte[] iv)
            throws Exception {

        Cipher cipher = initializeCipher(Cipher.ENCRYPT_MODE, key, iv);
        return cipher.doFinal(plaintext);
    }

    @Override
    public byte[] decrypt(byte[] ciphertext, byte[] key, byte[] iv)
            throws Exception {

        Cipher cipher = initializeCipher(Cipher.DECRYPT_MODE, key, iv);
        return cipher.doFinal(ciphertext);
    }

    @Override
    public String getName() {
        return "Library AES-128-GCM";
    }

    private Cipher initializeCipher(int mode, byte[] key, byte[] iv)
            throws Exception {

        if (key.length != NetworkConstants.AES_KEY_SIZE_BYTES) {
            throw new IllegalArgumentException("AES anahtarı 16 bayt olmalı");
        }

        if (iv.length != NetworkConstants.AES_IV_SIZE_BYTES) {
            throw new IllegalArgumentException("IV 12 bayt olmalı");
        }

        SecretKeySpec secretKey = new SecretKeySpec(key, "AES");
        GCMParameterSpec spec = new GCMParameterSpec(TAG_SIZE_BITS, iv);

        Cipher cipher = Cipher.getInstance(TRANSFORMATION);
        cipher.init(mode, secretKey, spec);

        return cipher;
    }
}