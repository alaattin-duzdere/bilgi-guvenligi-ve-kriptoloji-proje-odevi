package securechat.client.ui;

import securechat.client.ChatClient;
import securechat.client.dispatch.MessageDispatcher;
import securechat.client.error.ErrorHandler;
import securechat.client.handshake.ClientHandshake;
import securechat.client.handshake.InsecureHandshake;
import securechat.client.handshake.KeyExchangeHandshake;
import securechat.client.messaging.AckHandler;
import securechat.client.messaging.ReceivedTextMessage;
import securechat.client.messaging.TextHandler;
import securechat.client.net.TcpClient;
import securechat.client.session.ClientSessionManager;
import securechat.client.transfer.FileTransferHandler;
import securechat.client.transfer.ReceivedFile;
import securechat.codec.Codec;
import securechat.codec.JavaSerializationCodec;
import securechat.crypto.AesCipher;
import securechat.crypto.CommunicationMode;
import securechat.crypto.KeyExchange;
import securechat.crypto.KeyExchangeMethod;
import securechat.crypto.aes.library.LibraryAesCipher;
import securechat.crypto.aes.manual.ManualAesCipher;
import securechat.crypto.kex.KeyExchangeFactory;
import securechat.framing.LengthPrefixedFrameProtocol;
import securechat.protocol.ErrorPayload;
import securechat.protocol.MessageType;
import securechat.protocol.Message;

import java.io.IOException;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

public final class ChatClientFactory {

    private ChatClientFactory() {
    }

    public static ChatClient create(
            boolean useLibraryAes,
            Path downloadDirectory,
            Consumer<ReceivedTextMessage> onTextReceived,
            Consumer<ReceivedFile> onFileReceived,
            Consumer<ErrorPayload> onProtocolError,
            Consumer<Exception> onError
    ) {

        Codec codec = new JavaSerializationCodec();

        AesCipher aesCipher = useLibraryAes ? new LibraryAesCipher() : new ManualAesCipher();

        Map<KeyExchangeMethod, Supplier<KeyExchange>> factories =   new EnumMap<>(KeyExchangeMethod.class);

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
                                aesCipher,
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

        Consumer<String> sendAck = receiverId -> {
            try {
                sessionManager.getSessionBoundSender().send(
                        new Message(
                                MessageType.ACK,
                                null,
                                null,
                                receiverId,
                                new byte[0]
                        )
                );
            } catch (IOException | IllegalStateException e) {
                onError.accept(new IOException("Teslim onayı gönderilemedi", e));
            }
        };

        FileTransferHandler fileTransferHandler =
                new FileTransferHandler(
                        codec,
                        downloadDirectory,
                        file -> {
                            onFileReceived.accept(file);
                            sendAck.accept(file.senderId());
                        },
                        onError
                );

        MessageDispatcher dispatcher =
                new MessageDispatcher(
                        Map.of(
                                MessageType.TEXT_MESSAGE,
                                new TextHandler(message -> {
                                    onTextReceived.accept(message);
                                    sendAck.accept(message.senderId());
                                }),

                                MessageType.FILE_START,
                                fileTransferHandler,

                                MessageType.FILE_CHUNK,
                                fileTransferHandler,

                                MessageType.FILE_END,
                                fileTransferHandler,

                                MessageType.ERROR,
                                new ErrorHandler(codec, onProtocolError),

                                MessageType.ACK,
                                new AckHandler(ack -> System.out.println("Teslim onayı (ACK) alındı — " +ack.senderId()))
                        )
                );

        return new ChatClient(
                sessionManager,
                dispatcher,
                onError,
                codec,
                fileTransferHandler
        );
    }
}