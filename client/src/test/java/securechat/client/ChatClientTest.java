package securechat.client;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import securechat.client.dispatch.MessageDispatcher;
import securechat.client.handshake.InsecureHandshake;
import securechat.client.net.TcpClient;
import securechat.client.session.ClientSession;
import securechat.client.session.ClientSessionManager;
import securechat.client.session.SessionState;
import securechat.codec.Codec;
import securechat.codec.JavaSerializationCodec;
import securechat.crypto.CommunicationMode;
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
import java.time.Duration;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

@Timeout(10)
class ChatClientTest {

    private final FrameProtocol protocol =
            new LengthPrefixedFrameProtocol();

    private final Codec codec =
            new JavaSerializationCodec();

    private final Queue<Message> receivedMessages =
            new ConcurrentLinkedQueue<>();

    private final Queue<Exception> errors =
            new ConcurrentLinkedQueue<>();

    @Test
    void shouldInitiallyBeDisconnected() throws Exception {

        try (ChatClient client = createClient()) {

            assertEquals(
                    SessionState.DISCONNECTED,
                    client.getState()
            );

            assertTrue(client.getSession().isEmpty());
        }
    }

    @Test
    void shouldConnectAndStartListening() throws Exception {

        CountDownLatch release = new CountDownLatch(1);

        try (var executor = Executors.newVirtualThreadPerTaskExecutor();
             ServerSocket server = createServer();
             ChatClient client = createClient()) {

            var serverTask = executor.submit(() -> {
                try (Socket socket = server.accept()) {

                    completeHandshake(socket);

                    release.await(3, TimeUnit.SECONDS);
                }

                return null;
            });

            try {
                ClientSession session = connect(client, server);

                assertEquals("C1", session.clientId());
                assertEquals("Emirhan", session.displayName());

                assertEquals(
                        SessionState.CONNECTED,
                        client.getState()
                );

                assertEquals(
                        session,
                        client.getSession().orElseThrow()
                );

                assertFalse(
                        client.awaitTermination(Duration.ZERO)
                );

            } finally {
                release.countDown();
            }

            serverTask.get(3, TimeUnit.SECONDS);

            assertTrue(
                    client.awaitTermination(Duration.ofSeconds(3))
            );

            assertTrue(errors.isEmpty());
        }
    }

    @Test
    void shouldSendTextMessage() throws Exception {

        try (var executor = Executors.newVirtualThreadPerTaskExecutor();
             ServerSocket server = createServer();
             ChatClient client = createClient()) {

            var serverTask = executor.submit(() -> {
                try (Socket socket = server.accept()) {

                    completeHandshake(socket);

                    return readMessage(socket);
                }
            });

            connect(client, server);

            client.sendText("C2", "Merhaba Dünya");

            Message received =
                    serverTask.get(3, TimeUnit.SECONDS);

            assertEquals(
                    MessageType.TEXT_MESSAGE,
                    received.getType()
            );

            assertEquals("C2", received.getReceiverId());

            assertEquals(
                    "Merhaba Dünya",
                    new String(
                            received.getPayload(),
                            StandardCharsets.UTF_8
                    )
            );

            assertTrue(
                    client.awaitTermination(Duration.ofSeconds(3))
            );

            assertTrue(errors.isEmpty());
        }
    }

    @Test
    void shouldReceiveAndDispatchTextMessage()
            throws Exception {

        try (var executor = Executors.newVirtualThreadPerTaskExecutor();
             ServerSocket server = createServer();
             ChatClient client = createClient()) {

            var serverTask = executor.submit(() -> {
                try (Socket socket = server.accept()) {

                    completeHandshake(socket);

                    writeMessage(
                            socket,
                            createTextMessage("Nasılsın?")
                    );
                }

                return null;
            });

            connect(client, server);

            serverTask.get(3, TimeUnit.SECONDS);

            assertTrue(
                    client.awaitTermination(Duration.ofSeconds(3))
            );

            assertEquals(1, receivedMessages.size());

            Message received = receivedMessages.remove();

            assertEquals("C2", received.getSenderId());
            assertEquals("C1", received.getReceiverId());

            assertEquals(
                    "Nasılsın?",
                    new String(
                            received.getPayload(),
                            StandardCharsets.UTF_8
                    )
            );

            assertTrue(errors.isEmpty());
        }
    }

    @Test
    void shouldClearSessionWhenServerClosesConnection()
            throws Exception {

        try (var executor = Executors.newVirtualThreadPerTaskExecutor();
             ServerSocket server = createServer();
             ChatClient client = createClient()) {

            var serverTask = executor.submit(() -> {
                try (Socket socket = server.accept()) {

                    completeHandshake(socket);
                }

                return null;
            });

            connect(client, server);

            serverTask.get(3, TimeUnit.SECONDS);

            assertTrue(
                    client.awaitTermination(Duration.ofSeconds(3))
            );

            assertDisconnected(client);
            assertTrue(errors.isEmpty());
        }
    }

    @Test
    void shouldDisconnectAndTerminateListener()
            throws Exception {

        try (var executor = Executors.newVirtualThreadPerTaskExecutor();
             ServerSocket server = createServer();
             ChatClient client = createClient()) {

            var serverTask = executor.submit(() -> {
                try (Socket socket = server.accept()) {

                    completeHandshake(socket);

                    return socket.getInputStream().read();
                }
            });

            connect(client, server);

            client.disconnect();

            assertTrue(
                    client.awaitTermination(Duration.ofSeconds(3))
            );

            assertEquals(
                    -1,
                    serverTask.get(3, TimeUnit.SECONDS)
            );

            assertDisconnected(client);
            assertTrue(errors.isEmpty());
        }
    }

    @Test
    void shouldReconnectAfterListenerTerminates()
            throws Exception {

        try (var executor = Executors.newVirtualThreadPerTaskExecutor();
             ServerSocket server = createServer();
             ChatClient client = createClient()) {

            var firstTask = executor.submit(() -> {
                try (Socket socket = server.accept()) {

                    completeHandshake(socket);

                    return socket.getInputStream().read();
                }
            });

            connect(client, server);

            client.disconnect();

            assertTrue(
                    client.awaitTermination(Duration.ofSeconds(3))
            );

            assertEquals(
                    -1,
                    firstTask.get(3, TimeUnit.SECONDS)
            );

            assertDisconnected(client);

            var secondTask = executor.submit(() -> {
                try (Socket socket = server.accept()) {

                    completeHandshake(socket);

                    return readMessage(socket);
                }
            });

            connect(client, server);

            client.sendText("C2", "Yeni oturum");

            Message received =
                    secondTask.get(3, TimeUnit.SECONDS);

            assertEquals(
                    "Yeni oturum",
                    new String(
                            received.getPayload(),
                            StandardCharsets.UTF_8
                    )
            );

            assertTrue(
                    client.awaitTermination(Duration.ofSeconds(3))
            );

            assertDisconnected(client);
            assertTrue(errors.isEmpty());
        }
    }

    @Test
    void shouldRejectReconnectWhileOldListenerIsRunning()
            throws Exception {

        CountDownLatch handlerStarted = new CountDownLatch(1);
        CountDownLatch releaseHandler = new CountDownLatch(1);

        Consumer<Message> blockingHandler = message -> {

            handlerStarted.countDown();

            boolean interrupted = false;

            try {
                while (true) {

                    try {
                        releaseHandler.await();
                        break;

                    } catch (InterruptedException e) {
                        interrupted = true;
                    }
                }

            } finally {
                if (interrupted) {
                    Thread.currentThread().interrupt();
                }
            }
        };

        try (var executor = Executors.newVirtualThreadPerTaskExecutor();
             ServerSocket server = createServer();
             ChatClient client = createClient(blockingHandler)) {

            var serverTask = executor.submit(() -> {
                try (Socket socket = server.accept()) {

                    completeHandshake(socket);

                    writeMessage(
                            socket,
                            createTextMessage("Merhaba")
                    );

                    return socket.getInputStream().read();
                }
            });

            try {
                connect(client, server);

                assertTrue(
                        handlerStarted.await(3, TimeUnit.SECONDS)
                );

                client.disconnect();

                assertDisconnected(client);

                assertThrows(
                        IllegalStateException.class,
                        () -> connect(client, server)
                );

            } finally {
                releaseHandler.countDown();
            }

            assertTrue(
                    client.awaitTermination(Duration.ofSeconds(3))
            );

            serverTask.get(3, TimeUnit.SECONDS);

            assertTrue(errors.isEmpty());
        }
    }

    @Test
    void shouldRejectSendWhenDisconnected()
            throws Exception {

        try (ChatClient client = createClient()) {

            assertThrows(
                    IllegalStateException.class,
                    () -> client.sendText("C2", "Merhaba")
            );
        }
    }

    @Test
    void shouldReportDispatcherFailureAndDisconnect()
            throws Exception {

        IllegalStateException failure =
                new IllegalStateException("Handler hatası");

        try (var executor = Executors.newVirtualThreadPerTaskExecutor();
             ServerSocket server = createServer();
             ChatClient client = createClient(message -> {
                 throw failure;
             })) {

            var serverTask = executor.submit(() -> {
                try (Socket socket = server.accept()) {

                    completeHandshake(socket);

                    writeMessage(
                            socket,
                            createTextMessage("Merhaba")
                    );
                }

                return null;
            });

            connect(client, server);

            serverTask.get(3, TimeUnit.SECONDS);

            assertTrue(
                    client.awaitTermination(Duration.ofSeconds(3))
            );

            assertEquals(1, errors.size());
            assertSame(failure, errors.peek());

            assertDisconnected(client);
        }
    }

    @Test
    void shouldRemainDisconnectedWhenHandshakeFails()
            throws Exception {

        try (var executor = Executors.newVirtualThreadPerTaskExecutor();
             ServerSocket server = createServer();
             ChatClient client = createClient()) {

            var serverTask = executor.submit(() -> {
                try (Socket socket = server.accept()) {

                    socket.setSoTimeout(3000);

                    readMessage(socket);
                }

                return null;
            });

            assertThrows(
                    IOException.class,
                    () -> connect(client, server)
            );

            serverTask.get(3, TimeUnit.SECONDS);

            assertDisconnected(client);

            assertTrue(
                    client.awaitTermination(Duration.ZERO)
            );
        }
    }

    @Test
    void shouldAllowRepeatedDisconnect()
            throws Exception {

        try (ChatClient client = createClient()) {

            assertDoesNotThrow(client::disconnect);
            assertDoesNotThrow(client::disconnect);

            assertDisconnected(client);
        }
    }

    private ChatClient createClient() {

        return createClient(receivedMessages::add);
    }

    private ChatClient createClient(
            Consumer<Message> messageHandler
    ) {

        ClientSessionManager sessionManager =
                new ClientSessionManager(
                        () -> new TcpClient(protocol),
                        codec,
                        Map.of(
                                CommunicationMode.INSECURE,
                                new InsecureHandshake()
                        )
                );

        MessageDispatcher dispatcher =
                new MessageDispatcher(
                        Map.of(
                                MessageType.TEXT_MESSAGE,
                                messageHandler::accept
                        )
                );

        return new ChatClient(
                sessionManager,
                dispatcher,
                errors::add
        );
    }

    private ServerSocket createServer()
            throws IOException {

        ServerSocket server = new ServerSocket(0);

        server.setSoTimeout(3000);

        return server;
    }

    private ClientSession connect(
            ChatClient client,
            ServerSocket server
    ) throws IOException {

        return client.connect(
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

        WelcomePayload payload =
                new WelcomePayload("C1", "Emirhan");

        Message welcome = new Message(
                MessageType.WELCOME,
                CommunicationMode.INSECURE,
                Identities.SERVER,
                "C1",
                codec.encode(payload)
        );

        writeMessage(socket, welcome);
    }

    private Message createTextMessage(String text) {

        return new Message(
                MessageType.TEXT_MESSAGE,
                CommunicationMode.INSECURE,
                "C2",
                "C1",
                text.getBytes(StandardCharsets.UTF_8)
        );
    }

    private Message readMessage(Socket socket)
            throws IOException {

        byte[] data = protocol
                .read(socket.getInputStream())
                .orElseThrow();

        return codec.decode(data, Message.class);
    }

    private void writeMessage(
            Socket socket,
            Message message
    ) throws IOException {

        protocol.write(
                socket.getOutputStream(),
                codec.encode(message)
        );
    }

    private void assertDisconnected(ChatClient client) {

        assertEquals(
                SessionState.DISCONNECTED,
                client.getState()
        );

        assertTrue(client.getSession().isEmpty());
    }
}