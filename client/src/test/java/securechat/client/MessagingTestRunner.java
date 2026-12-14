package securechat.client;

import securechat.client.dispatch.MessageDispatcher;
import securechat.client.error.ErrorHandler;
import securechat.client.handshake.ClientHandshake;
import securechat.client.handshake.InsecureHandshake;
import securechat.client.handshake.KeyExchangeHandshake;
import securechat.client.messaging.AckHandler;
import securechat.client.messaging.ReceivedTextMessage;
import securechat.client.messaging.TextHandler;
import securechat.client.net.TcpClient;
import securechat.client.session.ClientSession;
import securechat.client.session.ClientSessionManager;
import securechat.client.session.SessionState;
import securechat.codec.Codec;
import securechat.codec.JavaSerializationCodec;
import securechat.crypto.CommunicationMode;
import securechat.crypto.KeyExchange;
import securechat.crypto.KeyExchangeMethod;
import securechat.crypto.aes.manual.ManualAesCipher;
import securechat.crypto.kex.KeyExchangeFactory;
import securechat.framing.LengthPrefixedFrameProtocol;
import securechat.protocol.ErrorCode;
import securechat.protocol.ErrorPayload;
import securechat.protocol.MessageType;

import java.security.SecureRandom;
import java.time.Duration;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

public final class MessagingTestRunner {

    private static final String HOST = "127.0.0.1";
    private static final int PORT = 5000;

    public static void main(String[] args) throws Exception {

        testMessaging(
                CommunicationMode.INSECURE,
                null,
                CommunicationMode.INSECURE,
                null
        );

        for (KeyExchangeMethod method : KeyExchangeMethod.values()) {

            testMessaging(
                    CommunicationMode.SECURE,
                    method,
                    CommunicationMode.SECURE,
                    method
            );
        }

        testMessaging(
                CommunicationMode.INSECURE,
                null,
                CommunicationMode.SECURE,
                KeyExchangeMethod.ECDH
        );

        testInvalidReceiver();

        System.out.println(
                "\nTÜM MESAJLAŞMA TESTLERİ BAŞARILI"
        );
    }

    private static void testMessaging(
            CommunicationMode firstMode,
            KeyExchangeMethod firstMethod,
            CommunicationMode secondMode,
            KeyExchangeMethod secondMethod
    ) throws Exception {

        System.out.println(
                "\nTest: " + firstMode + " / " + firstMethod
                        + " <-> "
                        + secondMode + " / " + secondMethod
        );

        BlockingQueue<ReceivedTextMessage> firstInbox =
                new LinkedBlockingQueue<>();

        BlockingQueue<ReceivedTextMessage> secondInbox =
                new LinkedBlockingQueue<>();

        BlockingQueue<ErrorPayload> protocolErrors =
                new LinkedBlockingQueue<>();

        AtomicReference<Exception> failure =
                new AtomicReference<>();

        try (ChatClient first = createClient(
                firstInbox, protocolErrors, failure
        );
             ChatClient second = createClient(
                     secondInbox, protocolErrors, failure
             )) {

            ClientSession firstSession = first.connect(
                    HOST,
                    PORT,
                    "Emirhan",
                    firstMode,
                    firstMethod
            );

            ClientSession secondSession = second.connect(
                    HOST,
                    PORT,
                    "TestClient",
                    secondMode,
                    secondMethod
            );

            String firstText = "Merhaba, nasılsın? ŞİĞÜÖÇ";
            String secondText = "İyiyim, teşekkür ederim.";

            first.sendText(
                    secondSession.clientId(),
                    firstText
            );

            verifyMessage(
                    secondInbox,
                    firstSession,
                    firstText
            );

            second.sendText(
                    firstSession.clientId(),
                    secondText
            );

            verifyMessage(
                    firstInbox,
                    secondSession,
                    secondText
            );

            for (int i = 1; i <= 5; i++) {

                first.sendText(
                        secondSession.clientId(),
                        "Mesaj " + i
                );
            }

            for (int i = 1; i <= 5; i++) {

                verifyMessage(
                        secondInbox,
                        firstSession,
                        "Mesaj " + i
                );
            }

            first.disconnect();
            second.disconnect();

            require(
                    first.awaitTermination(Duration.ofSeconds(5)),
                    "İlk listener sonlanmadı"
            );

            require(
                    second.awaitTermination(Duration.ofSeconds(5)),
                    "İkinci listener sonlanmadı"
            );

            require(
                    first.getState() == SessionState.DISCONNECTED,
                    "İlk oturum temizlenmedi"
            );

            require(
                    second.getState() == SessionState.DISCONNECTED,
                    "İkinci oturum temizlenmedi"
            );

            require(
                    protocolErrors.isEmpty(),
                    "Beklenmeyen protokol hatası: "
                            + protocolErrors
            );

            if (failure.get() != null) {
                throw failure.get();
            }

            System.out.println("BAŞARILI");
        }
    }

    private static void testInvalidReceiver()
            throws Exception {

        System.out.println("\nTest: Geçersiz alıcı");

        BlockingQueue<ReceivedTextMessage> inbox =
                new LinkedBlockingQueue<>();

        BlockingQueue<ErrorPayload> protocolErrors =
                new LinkedBlockingQueue<>();

        AtomicReference<Exception> failure =
                new AtomicReference<>();

        try (ChatClient client = createClient(
                inbox,
                protocolErrors,
                failure
        )) {

            client.connect(
                    HOST,
                    PORT,
                    "ErrorTestClient",
                    CommunicationMode.SECURE,
                    KeyExchangeMethod.ECDH
            );

            client.sendText(
                    "nonexistent-client",
                    "Test mesajı"
            );

            ErrorPayload error =
                    protocolErrors.poll(5, TimeUnit.SECONDS);

            require(
                    error != null,
                    "Sunucudan ERROR mesajı alınamadı"
            );

            require(
                    error.code() == ErrorCode.RECEIVER_NOT_FOUND,
                    "Beklenmeyen hata kodu: " + error.code()
            );

            require(
                    client.getState() == SessionState.CONNECTED,
                    "Hata sonrasında bağlantı kapandı"
            );

            client.disconnect();

            require(
                    client.awaitTermination(Duration.ofSeconds(5)),
                    "Listener sonlanmadı"
            );

            if (failure.get() != null) {
                throw failure.get();
            }

            System.out.println("BAŞARILI");
        }
    }

    private static ChatClient createClient(
            BlockingQueue<ReceivedTextMessage> inbox,
            BlockingQueue<ErrorPayload> protocolErrors,
            AtomicReference<Exception> failure
    ) {

        Codec codec = new JavaSerializationCodec();

        Map<KeyExchangeMethod, Supplier<KeyExchange>> factories =
                new EnumMap<>(KeyExchangeMethod.class);

        for (KeyExchangeMethod method : KeyExchangeMethod.values()) {

            factories.put(
                    method,
                    () -> KeyExchangeFactory.create(method)
            );
        }

        Map<CommunicationMode, ClientHandshake> handshakes =
                Map.of(
                        CommunicationMode.INSECURE,
                        new InsecureHandshake(),

                        CommunicationMode.SECURE,
                        new KeyExchangeHandshake(
                                factories,
                                new ManualAesCipher(),
                                new SecureRandom()
                        )
                );

        ClientSessionManager sessionManager =
                new ClientSessionManager(
                        () -> new TcpClient(
                                new LengthPrefixedFrameProtocol()
                        ),
                        codec,
                        handshakes
                );

        MessageDispatcher dispatcher =
                new MessageDispatcher(
                        Map.of(
                                MessageType.TEXT_MESSAGE,
                                new TextHandler(inbox::add),

                                MessageType.ERROR,
                                new ErrorHandler(
                                        codec,
                                        protocolErrors::add
                                ),

                                MessageType.ACK,
                                new AckHandler(ack -> {})
                        )
                );

        return new ChatClient(
                sessionManager,
                dispatcher,
                exception -> failure.compareAndSet(
                        null,
                        exception
                )
        );
    }

    private static void verifyMessage(
            BlockingQueue<ReceivedTextMessage> inbox,
            ClientSession sender,
            String expectedText
    ) throws InterruptedException {

        ReceivedTextMessage message =
                inbox.poll(5, TimeUnit.SECONDS);

        require(
                message != null,
                "Mesaj alınamadı: " + expectedText
        );

        require(
                Objects.equals(
                        sender.clientId(),
                        message.senderId()
                ),
                "Gönderici kimliği eşleşmiyor"
        );

        require(
                Objects.equals(
                        sender.displayName(),
                        message.senderName()
                ),
                "Gönderici adı eşleşmiyor"
        );

        require(
                expectedText.equals(message.text()),
                "Mesaj içeriği eşleşmiyor"
        );

        System.out.println(
                message.senderName() + ": " + message.text()
        );
    }

    private static void require(
            boolean condition,
            String message
    ) {

        if (!condition) {
            throw new IllegalStateException(message);
        }
    }
}