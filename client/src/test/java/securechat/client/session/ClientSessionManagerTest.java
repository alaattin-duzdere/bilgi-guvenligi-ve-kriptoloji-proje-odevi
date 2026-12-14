package securechat.client.session;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import securechat.client.handshake.InsecureHandshake;
import securechat.client.net.TcpClient;
import securechat.codec.Codec;
import securechat.codec.JavaSerializationCodec;
import securechat.crypto.CommunicationMode;
import securechat.crypto.KeyExchangeMethod;
import securechat.framing.FrameProtocol;
import securechat.framing.LengthPrefixedFrameProtocol;
import securechat.protocol.Identities;
import securechat.protocol.Message;
import securechat.protocol.MessageType;
import securechat.protocol.WelcomePayload;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

@Timeout(10)
class ClientSessionManagerTest {

    private final FrameProtocol protocol =
            new LengthPrefixedFrameProtocol();

    private final Codec codec =
            new JavaSerializationCodec();

    @Test
    void shouldConnectAndCompleteHandshake() throws Exception {

        try (var executor = Executors.newVirtualThreadPerTaskExecutor();
             ServerSocket server = new ServerSocket(0);
             ClientSessionManager manager = createManager()) {

            var serverTask = executor.submit(() -> {
                try (Socket socket = server.accept()) {

                    completeHandshake(socket);
                }

                return null;
            });

            ClientSession session = connect(manager, server);

            serverTask.get(3, TimeUnit.SECONDS);

            assertEquals("C1", session.clientId());
            assertEquals("Emirhan", session.displayName());
            assertEquals(SessionState.CONNECTED, manager.getState());
            assertEquals(session, manager.getSession().orElseThrow());
        }
    }

    @Test
    void shouldClearSessionWhenDisconnected() throws Exception {

        try (var executor = Executors.newVirtualThreadPerTaskExecutor();
             ServerSocket server = new ServerSocket(0);
             ClientSessionManager manager = createManager()) {

            var serverTask = executor.submit(() -> {
                try (Socket socket = server.accept()) {

                    completeHandshake(socket);
                }

                return null;
            });

            connect(manager, server);

            serverTask.get(3, TimeUnit.SECONDS);

            manager.disconnect();

            assertDisconnected(manager);
        }
    }

    @Test
    void shouldRemainDisconnectedWhenModeIsNull() throws Exception {

        try (ClientSessionManager manager = createManager()) {

            assertThrows(
                    NullPointerException.class,
                    () -> manager.connect(
                            "127.0.0.1",
                            8080,
                            "Emirhan",
                            null,
                            null
                    )
            );

            assertDisconnected(manager);
        }
    }

    @Test
    void shouldRejectSecureModeWithoutKexMethod() throws Exception {

        try (ClientSessionManager manager = new ClientSessionManager(
                () -> new TcpClient(protocol),
                codec,
                Map.of(
                        CommunicationMode.SECURE,
                        (channel, method) -> channel
                )
        )) {

            assertThrows(
                    IllegalArgumentException.class,
                    () -> manager.connect(
                            "127.0.0.1",
                            8080,
                            "Emirhan",
                            CommunicationMode.SECURE,
                            null
                    )
            );

            assertDisconnected(manager);
        }
    }

    @Test
    void shouldRejectUnsupportedCommunicationMode()
            throws Exception {

        try (ClientSessionManager manager = createManager()) {

            assertThrows(
                    IllegalArgumentException.class,
                    () -> manager.connect(
                            "127.0.0.1",
                            8080,
                            "Emirhan",
                            CommunicationMode.SECURE,
                            KeyExchangeMethod.ECDH
                    )
            );

            assertDisconnected(manager);
        }
    }

    @Test
    void shouldSendMessageWhenConnected() throws Exception {

        try (var executor = Executors.newVirtualThreadPerTaskExecutor();
             ServerSocket server = new ServerSocket(0);
             ClientSessionManager manager = createManager()) {

            var serverTask = executor.submit(() -> {
                try (Socket socket = server.accept()) {

                    completeHandshake(socket);

                    return readMessage(socket);
                }
            });

            connect(manager, server);

            Message sent = createTextMessage(
                    "C1", "C2", "Merhaba"
            );

            manager.getMessageSender().send(sent);

            Message received = serverTask.get(
                    3, TimeUnit.SECONDS
            );

            assertEquals(MessageType.TEXT_MESSAGE, received.getType());
            assertEquals("C1", received.getSenderId());
            assertEquals("C2", received.getReceiverId());
            assertArrayEquals(sent.getPayload(), received.getPayload());
        }
    }

    @Test
    void shouldReceiveMessageWhenConnected() throws Exception {

        try (var executor = Executors.newVirtualThreadPerTaskExecutor();
             ServerSocket server = new ServerSocket(0);
             ClientSessionManager manager = createManager()) {

            Message incoming = createTextMessage(
                    "C2", "C1", "Nasılsın?"
            );

            var serverTask = executor.submit(() -> {
                try (Socket socket = server.accept()) {

                    completeHandshake(socket);

                    writeMessage(socket, incoming);
                }

                return null;
            });

            connect(manager, server);

            Message received = manager.getMessageReceiver()
                    .receive()
                    .orElseThrow();

            assertEquals(MessageType.TEXT_MESSAGE, received.getType());
            assertEquals("C2", received.getSenderId());
            assertEquals("C1", received.getReceiverId());
            assertArrayEquals(
                    incoming.getPayload(),
                    received.getPayload()
            );

            serverTask.get(3, TimeUnit.SECONDS);
        }
    }

    @Test
    void shouldRejectSendWhenDisconnected() throws Exception {

        try (ClientSessionManager manager = createManager()) {

            Message message = createTextMessage(
                    "C1", "C2", "Merhaba"
            );

            assertThrows(
                    IllegalStateException.class,
                    () -> manager.getMessageSender().send(message)
            );
        }
    }

    @Test
    void shouldRejectReceiveWhenDisconnected() throws Exception {

        try (ClientSessionManager manager = createManager()) {

            assertThrows(
                    IllegalStateException.class,
                    manager.getMessageReceiver()::receive
            );
        }
    }

    @Test
    void shouldRejectNullMessage() throws Exception {

        try (var executor = Executors.newVirtualThreadPerTaskExecutor();
             ServerSocket server = new ServerSocket(0);
             ClientSessionManager manager = createManager()) {

            var serverTask = executor.submit(() -> {
                try (Socket socket = server.accept()) {

                    completeHandshake(socket);
                }

                return null;
            });

            connect(manager, server);

            assertThrows(
                    NullPointerException.class,
                    () -> manager.getMessageSender().send(null)
            );

            serverTask.get(3, TimeUnit.SECONDS);
        }
    }

    @Test
    void shouldReturnEmptyWhenServerClosesConnection()
            throws Exception {

        try (var executor = Executors.newVirtualThreadPerTaskExecutor();
             ServerSocket server = new ServerSocket(0);
             ClientSessionManager manager = createManager()) {

            var serverTask = executor.submit(() -> {
                try (Socket socket = server.accept()) {

                    completeHandshake(socket);
                }

                return null;
            });

            connect(manager, server);

            serverTask.get(3, TimeUnit.SECONDS);

            assertTrue(
                    manager.getMessageReceiver().receive().isEmpty()
            );
        }
    }

    @Test
    void shouldRejectMessagingAfterDisconnect() throws Exception {

        try (var executor = Executors.newVirtualThreadPerTaskExecutor();
             ServerSocket server = new ServerSocket(0);
             ClientSessionManager manager = createManager()) {

            var serverTask = executor.submit(() -> {
                try (Socket socket = server.accept()) {

                    completeHandshake(socket);
                }

                return null;
            });

            connect(manager, server);

            serverTask.get(3, TimeUnit.SECONDS);

            manager.disconnect();

            assertThrows(
                    IllegalStateException.class,
                    () -> manager.getMessageSender().send(
                            createTextMessage("C1", "C2", "Merhaba")
                    )
            );

            assertThrows(
                    IllegalStateException.class,
                    manager.getMessageReceiver()::receive
            );
        }
    }

    @Test
    void shouldCreateNewTcpClientForEachSession()
            throws Exception {

        List<TcpClient> clients = new ArrayList<>();

        try (var executor = Executors.newVirtualThreadPerTaskExecutor();
             ServerSocket server = new ServerSocket(0);
             ClientSessionManager manager = new ClientSessionManager(
                     () -> {
                         TcpClient client = new TcpClient(protocol);
                         clients.add(client);
                         return client;
                     },
                     codec,
                     Map.of(
                             CommunicationMode.INSECURE,
                             new InsecureHandshake()
                     )
             )) {

            var firstTask = executor.submit(() -> {
                try (Socket socket = server.accept()) {

                    completeHandshake(socket);
                }

                return null;
            });

            connect(manager, server);

            firstTask.get(3, TimeUnit.SECONDS);

            manager.disconnect();

            assertDisconnected(manager);
            assertEquals(1, clients.size());
            assertFalse(clients.getFirst().isConnected());

            var secondTask = executor.submit(() -> {
                try (Socket socket = server.accept()) {

                    completeHandshake(socket);

                    return readMessage(socket);
                }
            });

            connect(manager, server);

            assertEquals(2, clients.size());
            assertNotSame(clients.get(0), clients.get(1));

            assertFalse(clients.get(0).isConnected());
            assertTrue(clients.get(1).isConnected());

            manager.getMessageSender().send(
                    createTextMessage("C1", "C2", "Yeni oturum")
            );

            Message received = secondTask.get(
                    3, TimeUnit.SECONDS
            );

            assertEquals(
                    "Yeni oturum",
                    new String(
                            received.getPayload(),
                            StandardCharsets.UTF_8
                    )
            );
        }
    }

    @Test
    void shouldRejectConcurrentConnectionAttempts()
            throws Exception {

        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger createdClients = new AtomicInteger();

        try (var executor = Executors.newVirtualThreadPerTaskExecutor();
             ServerSocket server = new ServerSocket(0);
             ClientSessionManager manager = new ClientSessionManager(
                     () -> {
                         createdClients.incrementAndGet();
                         return new TcpClient(protocol);
                     },
                     codec,
                     Map.of(
                             CommunicationMode.INSECURE,
                             new InsecureHandshake()
                     )
             )) {

            server.setSoTimeout(3000);

            var serverTask = executor.submit(() -> {
                try (Socket socket = server.accept()) {

                    completeHandshake(socket);
                }

                return null;
            });

            var first = executor.submit(() -> {

                start.await();

                try {
                    connect(manager, server);
                    return true;
                } catch (IllegalStateException e) {
                    return false;
                }
            });

            var second = executor.submit(() -> {

                start.await();

                try {
                    connect(manager, server);
                    return true;
                } catch (IllegalStateException e) {
                    return false;
                }
            });

            start.countDown();

            boolean firstConnected =
                    first.get(3, TimeUnit.SECONDS);

            boolean secondConnected =
                    second.get(3, TimeUnit.SECONDS);

            serverTask.get(3, TimeUnit.SECONDS);

            assertNotEquals(firstConnected, secondConnected);
            assertEquals(1, createdClients.get());
            assertEquals(SessionState.CONNECTED, manager.getState());
        }
    }

    @Test
    void shouldClearSessionWhenHandshakeFails()
            throws Exception {

        try (var executor = Executors.newVirtualThreadPerTaskExecutor();
             ServerSocket server = new ServerSocket(0);
             ClientSessionManager manager = createManager()) {

            var serverTask = executor.submit(() -> {
                try (Socket socket = server.accept()) {

                    socket.setSoTimeout(3000);

                    readMessage(socket);

                    // WELCOME göndermeden bağlantıyı kapat.
                }

                return null;
            });

            assertThrows(
                    IOException.class,
                    () -> connect(manager, server)
            );

            serverTask.get(3, TimeUnit.SECONDS);

            assertDisconnected(manager);
        }
    }

    @Test
    void shouldClearSessionWhenClientFactoryFails()
            throws Exception {

        IllegalStateException failure =
                new IllegalStateException("Factory hatası");

        try (ClientSessionManager manager = new ClientSessionManager(
                () -> {
                    throw failure;
                },
                codec,
                Map.of(
                        CommunicationMode.INSECURE,
                        new InsecureHandshake()
                )
        )) {

            IllegalStateException exception = assertThrows(
                    IllegalStateException.class,
                    () -> manager.connect(
                            "127.0.0.1",
                            8080,
                            "Emirhan",
                            CommunicationMode.INSECURE,
                            null
                    )
            );

            assertSame(failure, exception);
            assertDisconnected(manager);
        }
    }

    @Test
    void shouldAllowRepeatedDisconnect() throws Exception {

        try (var executor = Executors.newVirtualThreadPerTaskExecutor();
             ServerSocket server = new ServerSocket(0);
             ClientSessionManager manager = createManager()) {

            var serverTask = executor.submit(() -> {
                try (Socket socket = server.accept()) {

                    completeHandshake(socket);
                }

                return null;
            });

            connect(manager, server);

            serverTask.get(3, TimeUnit.SECONDS);

            manager.disconnect();

            assertDoesNotThrow(manager::disconnect);

            assertDisconnected(manager);
        }
    }

    @Test
    void shouldRejectNullClientFactory() {

        assertThrows(
                NullPointerException.class,
                () -> new ClientSessionManager(
                        null,
                        codec,
                        Map.of(
                                CommunicationMode.INSECURE,
                                new InsecureHandshake()
                        )
                )
        );
    }

    private ClientSessionManager createManager() {

        return new ClientSessionManager(
                () -> new TcpClient(protocol),
                codec,
                Map.of(
                        CommunicationMode.INSECURE,
                        new InsecureHandshake()
                )
        );
    }

    private ClientSession connect(
            ClientSessionManager manager,
            ServerSocket server
    ) throws IOException {

        return manager.connect(
                "127.0.0.1",
                server.getLocalPort(),
                "Emirhan",
                CommunicationMode.INSECURE,
                null
        );
    }

    private void completeHandshake(Socket socket)
            throws IOException {

        socket.setSoTimeout(3000);

        Message hello = readMessage(socket);

        assertEquals(MessageType.HELLO, hello.getType());
        assertEquals(CommunicationMode.INSECURE, hello.getMode());
        assertEquals(Identities.SERVER, hello.getReceiverId());
        assertNull(hello.getKexMethod());

        WelcomePayload welcomePayload =
                new WelcomePayload("C1", "Emirhan");

        Message welcome = new Message(
                MessageType.WELCOME,
                CommunicationMode.INSECURE,
                Identities.SERVER,
                "C1",
                codec.encode(welcomePayload)
        );

        writeMessage(socket, welcome);
    }

    private Message readMessage(Socket socket)
            throws IOException {

        byte[] data = protocol
                .read(socket.getInputStream())
                .orElseThrow();

        return codec.decode(data, Message.class);
    }

    private void writeMessage(Socket socket, Message message)
            throws IOException {

        protocol.write(
                socket.getOutputStream(),
                codec.encode(message)
        );
    }

    private Message createTextMessage(
            String senderId,
            String receiverId,
            String text
    ) {

        return new Message(
                MessageType.TEXT_MESSAGE,
                CommunicationMode.INSECURE,
                senderId,
                receiverId,
                text.getBytes(StandardCharsets.UTF_8)
        );
    }

    private void assertDisconnected(
            ClientSessionManager manager
    ) {

        assertEquals(
                SessionState.DISCONNECTED,
                manager.getState()
        );

        assertTrue(manager.getSession().isEmpty());
    }
}