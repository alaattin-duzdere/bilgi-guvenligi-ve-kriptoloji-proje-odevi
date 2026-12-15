package securechat.client;

import securechat.client.dispatch.MessageDispatcher;
import securechat.client.error.ErrorHandler;
import securechat.client.handshake.ClientHandshake;
import securechat.client.handshake.InsecureHandshake;
import securechat.client.handshake.KeyExchangeHandshake;
import securechat.client.messaging.AckHandler;
import securechat.client.net.TcpClient;
import securechat.client.session.ClientSession;
import securechat.client.session.ClientSessionManager;
import securechat.client.session.SessionState;
import securechat.client.transfer.FileTransferHandler;
import securechat.client.transfer.ReceivedFile;
import securechat.codec.Codec;
import securechat.codec.JavaSerializationCodec;
import securechat.crypto.CommunicationMode;
import securechat.crypto.KeyExchange;
import securechat.crypto.KeyExchangeMethod;
import securechat.crypto.aes.manual.ManualAesCipher;
import securechat.crypto.kex.KeyExchangeFactory;
import securechat.framing.LengthPrefixedFrameProtocol;
import securechat.protocol.ErrorPayload;
import securechat.protocol.MessageType;

import java.nio.file.Files;
import java.nio.file.Path;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static securechat.constant.NetworkConstants.DEFAULT_CHUNK_SIZE_BYTES;
import static securechat.constant.NetworkConstants.MAX_FILE_SIZE_BYTES;

public final class FileTransferTestRunner {

    private static final String HOST = "127.0.0.1";
    private static final int PORT = 5000;

    public static void main(String[] args) throws Exception {

        require(
                args.length == 1,
                "Test edilecek PDF dosyasının yolunu belirtin"
        );

        Path sourceFile = Path.of(args[0])
                .toAbsolutePath()
                .normalize();

        require(
                Files.isRegularFile(sourceFile),
                "PDF dosyası bulunamadı"
        );

        require(
                Files.size(sourceFile) > DEFAULT_CHUNK_SIZE_BYTES,
                "Birden fazla parça oluşturacak bir PDF seçin"
        );

        require(
                Files.size(sourceFile) <= MAX_FILE_SIZE_BYTES,
                "Dosya boyutu sınırı aşıldı"
        );

        Path downloadDirectory =
                Files.createTempDirectory("securechat-file-test-");

        System.out.println("Kaynak dosya: " + sourceFile);
        System.out.println("Dosya boyutu: " + Files.size(sourceFile));
        System.out.println("Test dizini: " + downloadDirectory);

        testFileTransfer(
                sourceFile,
                downloadDirectory,
                CommunicationMode.INSECURE,
                null,
                CommunicationMode.INSECURE,
                null
        );

        for (KeyExchangeMethod method : KeyExchangeMethod.values()) {

            testFileTransfer(
                    sourceFile,
                    downloadDirectory,
                    CommunicationMode.SECURE,
                    method,
                    CommunicationMode.SECURE,
                    method
            );
        }

        testFileTransfer(
                sourceFile,
                downloadDirectory,
                CommunicationMode.INSECURE,
                null,
                CommunicationMode.SECURE,
                KeyExchangeMethod.ECDH
        );

        testFileTransfer(
                sourceFile,
                downloadDirectory,
                CommunicationMode.SECURE,
                KeyExchangeMethod.ECDH,
                CommunicationMode.INSECURE,
                null
        );

        System.out.println(
                "\nTÜM DOSYA TRANSFERİ TESTLERİ BAŞARILI"
        );

        System.out.println(
                "Alınan dosyalar: " + downloadDirectory
        );
    }

    private static void testFileTransfer(
            Path sourceFile,
            Path downloadDirectory,
            CommunicationMode firstMode,
            KeyExchangeMethod firstMethod,
            CommunicationMode secondMode,
            KeyExchangeMethod secondMethod
    ) throws Exception {

        System.out.println(
                "\nTest: " + firstMode + " / " + firstMethod
                        + " -> "
                        + secondMode + " / " + secondMethod
        );

        BlockingQueue<ReceivedFile> firstInbox =
                new LinkedBlockingQueue<>();

        BlockingQueue<ReceivedFile> secondInbox =
                new LinkedBlockingQueue<>();

        BlockingQueue<ErrorPayload> protocolErrors =
                new LinkedBlockingQueue<>();

        AtomicReference<Exception> failure =
                new AtomicReference<>();

        try (ChatClient first = createClient(
                downloadDirectory,
                firstInbox,
                protocolErrors,
                failure
        );
             ChatClient second = createClient(
                     downloadDirectory,
                     secondInbox,
                     protocolErrors,
                     failure
             )) {

            ClientSession firstSession = first.connect(
                    HOST,
                    PORT,
                    "FileSender",
                    firstMode,
                    firstMethod
            );

            ClientSession secondSession = second.connect(
                    HOST,
                    PORT,
                    "FileReceiver",
                    secondMode,
                    secondMethod
            );

            long startTime = System.nanoTime();

            System.out.println("Dosya gönderimi başlatılıyor");

            first.sendFile(
                    secondSession.clientId(),
                    sourceFile
            );

            System.out.println("Dosya gönderimi tamamlandı");

            verifyFile(
                    secondInbox,
                    firstSession,
                    sourceFile,
                    failure
            );

            long elapsedTime = System.nanoTime() - startTime;

            System.out.printf(
                    "Transfer süresi: %.2f ms%n",
                    elapsedTime / 1_000_000.0
            );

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

    private static ChatClient createClient(
            Path downloadDirectory,
            BlockingQueue<ReceivedFile> inbox,
            BlockingQueue<ErrorPayload> protocolErrors,
            AtomicReference<Exception> failure
    ) {

        Codec codec = new JavaSerializationCodec();

        Consumer<Exception> errorHandler =
                exception -> failure.compareAndSet(null, exception);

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

        FileTransferHandler fileTransferHandler =
                new FileTransferHandler(
                        codec,
                        downloadDirectory,
                        inbox::add,
                        errorHandler
                );

        MessageDispatcher dispatcher =
                new MessageDispatcher(
                        Map.of(
                                MessageType.FILE_START,
                                fileTransferHandler,

                                MessageType.FILE_CHUNK,
                                fileTransferHandler,

                                MessageType.FILE_END,
                                fileTransferHandler,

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
                errorHandler,
                codec,
                fileTransferHandler
        );
    }

    private static void verifyFile(
            BlockingQueue<ReceivedFile> inbox,
            ClientSession sender,
            Path sourceFile,
            AtomicReference<Exception> failure
    ) throws Exception {

        ReceivedFile receivedFile =
                inbox.poll(60, TimeUnit.SECONDS);

        if (failure.get() != null) {
            throw failure.get();
        }

        require(
                receivedFile != null,
                "Dosya alınamadı"
        );

        require(
                Objects.equals(
                        sender.clientId(),
                        receivedFile.senderId()
                ),
                "Gönderici kimliği eşleşmiyor"
        );

        require(
                Objects.equals(
                        sender.displayName(),
                        receivedFile.senderName()
                ),
                "Gönderici adı eşleşmiyor"
        );

        require(
                sourceFile.getFileName().toString()
                        .equals(receivedFile.fileName()),
                "Dosya adı eşleşmiyor"
        );

        require(
                Files.isRegularFile(receivedFile.filePath()),
                "Alınan dosya diskte bulunamadı"
        );

        require(
                Files.size(sourceFile) == receivedFile.fileSize(),
                "Dosya metadata boyutu eşleşmiyor"
        );

        require(
                Files.size(sourceFile)
                        == Files.size(receivedFile.filePath()),
                "Dosya boyutları eşleşmiyor"
        );

        require(
                MessageDigest.isEqual(
                        calculateSha256(sourceFile),
                        calculateSha256(receivedFile.filePath())
                ),
                "SHA-256 özetleri eşleşmiyor"
        );

        require(
                Files.mismatch(
                        sourceFile,
                        receivedFile.filePath()
                ) == -1,
                "Dosya içerikleri eşleşmiyor"
        );

        System.out.println(
                "Alınan dosya: " + receivedFile.filePath()
        );

        System.out.println("Dosya boyutu: DOĞRU");
        System.out.println("Gönderici bilgileri: DOĞRU");
        System.out.println("SHA-256 doğrulaması: BAŞARILI");
        System.out.println("Dosya içeriği: BİREBİR AYNI");
    }

    private static byte[] calculateSha256(Path file)
            throws Exception {

        MessageDigest digest =
                MessageDigest.getInstance("SHA-256");

        try (InputStream input = Files.newInputStream(file)) {

            byte[] buffer = new byte[8192];

            int bytesRead;

            while ((bytesRead = input.read(buffer)) != -1) {
                digest.update(buffer, 0, bytesRead);
            }
        }

        return digest.digest();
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