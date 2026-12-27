package securechat.handshake;

import securechat.crypto.AesCipher;
import securechat.crypto.KeyExchangeMethod;
import securechat.protocol.ErrorCode;
import securechat.channel.SecureMessageChannel;
import securechat.session.Session;

import java.security.SecureRandom;

/** Anahtar hazır olunca session'ın düz kanalını SecureMessageChannel ile değiştirir. */
public final class SecureChannelInstaller implements SessionKeyInstaller {

    private static final System.Logger LOG = System.getLogger(SecureChannelInstaller.class.getName());
    private static final int AES_128_KEY_BYTES = 16;

    private final AesCipher cipher;
    private final SecureRandom random = new SecureRandom();

    public SecureChannelInstaller(AesCipher cipher) {
        this.cipher = cipher;
    }

    @Override
    public void install(Session session, KeyExchangeMethod method, byte[] key) throws HandshakeException {
        if (key == null || key.length != AES_128_KEY_BYTES) {
            LOG.log(System.Logger.Level.ERROR, "{0}: anahtar uzunluğu {1}, 16 bekleniyordu",
                    method, key == null ? "null" : key.length);
            throw new HandshakeException(ErrorCode.HANDSHAKE_FAILED, "Üretilen anahtar AES-128 için uygun değil");
        }
        SecureMessageChannel secureMessageChannel = new SecureMessageChannel(session.channel(), key, cipher, random);
        session.replaceChannel(secureMessageChannel);
        LOG.log(System.Logger.Level.INFO, "Güvenli kanal kuruldu: {0} ({1}, {2})",
                session.clientId(), method, cipher.getName());
    }
}
