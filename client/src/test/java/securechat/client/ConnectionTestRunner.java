package securechat.client;

import securechat.client.handshake.ClientHandshake;
import securechat.client.handshake.InsecureHandshake;
import securechat.client.handshake.KeyExchangeHandshake;
import securechat.client.net.TcpClient;
import securechat.client.session.ClientSession;
import securechat.client.session.ClientSessionManager;
import securechat.codec.JavaSerializationCodec;
import securechat.crypto.CommunicationMode;
import securechat.crypto.KeyExchange;
import securechat.crypto.KeyExchangeMethod;
import securechat.crypto.aes.manual.ManualAesCipher;
import securechat.crypto.kex.KeyExchangeFactory;
import securechat.framing.LengthPrefixedFrameProtocol;

import java.security.SecureRandom;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.Supplier;

public class    ConnectionTestRunner {

    public static void main(String[] args) {

        Map<KeyExchangeMethod, Supplier<KeyExchange>> factories =
                new EnumMap<>(KeyExchangeMethod.class);

        for (KeyExchangeMethod method : KeyExchangeMethod.values()) {
            factories.put(method, () -> KeyExchangeFactory.create(method));
        }

        Map<CommunicationMode, ClientHandshake> handshakes = Map.of(
                CommunicationMode.INSECURE,
                new InsecureHandshake(),

                CommunicationMode.SECURE,
                new KeyExchangeHandshake(
                        factories,
                        new ManualAesCipher(),
                        new SecureRandom()
                )
        );

        testConnection(
                handshakes,
                CommunicationMode.INSECURE,
                null
        );

        for (KeyExchangeMethod method : KeyExchangeMethod.values()) {
            testConnection(
                    handshakes,
                    CommunicationMode.SECURE,
                    method
            );
        }
    }

    private static void testConnection(
            Map<CommunicationMode, ClientHandshake> handshakes,
            CommunicationMode mode,
            KeyExchangeMethod method
    ) {

        System.out.println("\nTest: " + mode + " / " + method);

        try (ClientSessionManager manager = new ClientSessionManager(
                () -> new TcpClient(new LengthPrefixedFrameProtocol()),
                new JavaSerializationCodec(),
                handshakes
        )) {

            ClientSession session = manager.connect(
                    "127.0.0.1",
                    5000,
                    "TestClient",
                    mode,
                    method
            );

            System.out.println("BAŞARILI");
            System.out.println("Client ID: " + session.clientId());
            System.out.println("State: " + manager.getState());

        } catch (Exception e) {
            System.err.println("BAŞARISIZ: " + e.getMessage());
            e.printStackTrace();
        }
    }
}