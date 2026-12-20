package securechat;

import securechat.codec.Codec;
import securechat.codec.JavaSerializationCodec;
import securechat.crypto.AesCipher;
import securechat.crypto.CommunicationMode;
import securechat.crypto.KeyExchange;
import securechat.crypto.KeyExchangeMethod;
import securechat.crypto.aes.library.LibraryAesCipher;
import securechat.crypto.aes.manual.ManualAesCipher;
import securechat.crypto.kex.KeyExchangeFactory;
import securechat.dispatch.*;
import securechat.framing.LengthPrefixedFrameProtocol;
import securechat.handshake.*;
import securechat.protocol.MessageType;
import securechat.channel.CodecMessageChannel;
import securechat.core.ChannelFactory;
import securechat.core.Server;
import securechat.handler.SessionHandler;
import securechat.message.ServerMessages;
import securechat.net.ServerConfig;
import securechat.net.TcpServer;
import securechat.routing.RegistryRouter;
import securechat.routing.Router;
import securechat.session.InMemorySessionRegistry;
import securechat.session.LoggingSessionListener;
import securechat.session.SequentialClientIdGenerator;
import securechat.session.SessionRegistry;
import securechat.transfer.*;

import java.nio.file.Path;
import java.time.Duration;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

public final class Main {

    private static final System.Logger LOG = System.getLogger(Main.class.getName());

    public static void main(String[] args) throws Exception {
        int port = args.length > 0 ? Integer.parseInt(args[0]) : ServerConfig.DEFAULT_PORT;

        Codec codec = new JavaSerializationCodec();

        ChannelFactory channels = connection -> new CodecMessageChannel(connection, codec);
        ServerMessages serverMessages = new ServerMessages(codec);
        SessionRegistry registry = new InMemorySessionRegistry();
        Router router = new RegistryRouter(registry, serverMessages);

        String storageDir = "received";

        TransferRegistry transfers = new TransferRegistry();
        FileStore fileStore = new DiskFileStore(Path.of(storageDir));

        MessageDispatcher dispatcher = new TypeDispatcher(List.of(
                new TextHandler(router),
                new FileHandler(codec, fileStore, TransferPolicy.
                        defaults(), transfers,
                        registry, router, serverMessages),
                new ForwardingHandler(Set.of(MessageType.ACK), router)
        ), serverMessages);

        Map<KeyExchangeMethod, Supplier<KeyExchange>> kexFactories = new EnumMap<>(KeyExchangeMethod.class);
        for (KeyExchangeMethod method : KeyExchangeMethod.values()) {
            kexFactories.put(method, () -> KeyExchangeFactory.create(method));
        }

        String aesName = "manual";
        AesCipher aes = switch (aesName) {
            case "manual" -> new ManualAesCipher();
            case "library" -> new LibraryAesCipher();
            default -> throw new IllegalArgumentException("Bilinmeyen AES: " + aesName);
        };

        SessionKeyInstaller keyInstaller = new SecureChannelInstaller(aes);

        Map<CommunicationMode, Handshake> handshakes = Map.of(
                CommunicationMode.INSECURE, new InsecureHandshake(),
                CommunicationMode.SECURE, new KeyExchangeHandshake(kexFactories, keyInstaller));

        SessionHandler handler = new SessionHandler(
                channels, codec, serverMessages,
                new SequentialClientIdGenerator(), registry, dispatcher,
                List.of(new LoggingSessionListener(),new TransferCleanupListener(transfers)),
                handshakes, Duration.ofSeconds(10));

        Server server = new TcpServer(new ServerConfig(port), new LengthPrefixedFrameProtocol(), handler);
        Runtime.getRuntime().addShutdownHook(new Thread(server::stop));
        server.start();
    }
}
