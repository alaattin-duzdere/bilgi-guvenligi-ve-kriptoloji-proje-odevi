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
import java.util.Map;
import java.util.concurrent.Executors;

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
                    socket.setSoTimeout(3000);

                    Message hello = readMessage(socket);

                    assertEquals(MessageType.HELLO, hello.getType());
                    assertEquals(CommunicationMode.INSECURE, hello.getMode());
                    assertEquals(Identities.SERVER, hello.getReceiverId());
                    assertNull(hello.getKexMethod());

                    sendWelcome(socket);
                }

                return null;
            });

            ClientSession session = connect(manager, server);

            serverTask.get();

            assertEquals("C1", session.clientId());
            assertEquals("Emirhan", session.displayName());
            assertEquals(SessionState.CONNECTED, manager.getState());
            assertTrue(manager.getSession().isPresent());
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

            serverTask.get();

            assertEquals(SessionState.CONNECTED, manager.getState());

            manager.disconnect();

            assertEquals(SessionState.DISCONNECTED, manager.getState());
            assertTrue(manager.getSession().isEmpty());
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

            assertEquals(SessionState.DISCONNECTED, manager.getState());
            assertTrue(manager.getSession().isEmpty());
        }
    }

    @Test
    void shouldRejectSecureModeWithoutKexMethod() throws Exception {

        try (ClientSessionManager manager = new ClientSessionManager(
                new TcpClient(protocol),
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

            assertEquals(SessionState.DISCONNECTED, manager.getState());
            assertTrue(manager.getSession().isEmpty());
        }
    }

    @Test
    void shouldRejectUnsupportedCommunicationMode() throws Exception {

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

            assertEquals(SessionState.DISCONNECTED, manager.getState());
            assertTrue(manager.getSession().isEmpty());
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

            Message outgoing = createTextMessage(
                    "C1",
                    "C2",
                    "Merhaba"
            );

            manager.getMessageSender().send(outgoing);

            Message received = serverTask.get();

            assertEquals(MessageType.TEXT_MESSAGE, received.getType());
            assertEquals(CommunicationMode.INSECURE, received.getMode());
            assertEquals("C1", received.getSenderId());
            assertEquals("C2", received.getReceiverId());
            assertArrayEquals(
                    outgoing.getPayload(),
                    received.getPayload()
            );
        }
    }

    @Test
    void shouldReceiveMessageWhenConnected() throws Exception {

        try (var executor = Executors.newVirtualThreadPerTaskExecutor();
             ServerSocket server = new ServerSocket(0);
             ClientSessionManager manager = createManager()) {

            var serverTask = executor.submit(() -> {
                try (Socket socket = server.accept()) {

                    completeHandshake(socket);

                    Message message = createTextMessage(
                            "C2",
                            "C1",
                            "Nasılsın?"
                    );

                    writeMessage(socket, message);
                }

                return null;
            });

            connect(manager, server);

            Message received = manager.getMessageReceiver().receive().orElseThrow();

            serverTask.get();

            assertEquals(MessageType.TEXT_MESSAGE, received.getType());
            assertEquals(CommunicationMode.INSECURE, received.getMode());
            assertEquals("C2", received.getSenderId());
            assertEquals("C1", received.getReceiverId());

            assertEquals(
                    "Nasılsın?",
                    new String(
                            received.getPayload(),
                            StandardCharsets.UTF_8
                    )
            );
        }
    }

    @Test
    void shouldRejectSendWhenDisconnected() throws Exception {

        try (ClientSessionManager manager = createManager()) {

            Message message = createTextMessage(
                    "C1",
                    "C2",
                    "Merhaba"
            );

            assertThrows(
                    IllegalStateException.class,
                    () -> manager.getMessageSender().send(message)
            );

            assertEquals(SessionState.DISCONNECTED, manager.getState());
        }
    }

    @Test
    void shouldRejectReceiveWhenDisconnected() throws Exception {

        try (ClientSessionManager manager = createManager()) {

            assertThrows(
                    IllegalStateException.class,
                    manager.getMessageReceiver()::receive
            );

            assertEquals(SessionState.DISCONNECTED, manager.getState());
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

            serverTask.get();

            assertThrows(
                    NullPointerException.class,
                    () -> manager.getMessageSender().send(null)
            );

            assertEquals(SessionState.CONNECTED, manager.getState());
        }
    }

    @Test
    void shouldReturnEmptyWhenServerClosesConnection() throws Exception {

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

            serverTask.get();

            assertTrue(manager.getMessageReceiver().receive().isEmpty());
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

            serverTask.get();

            manager.disconnect();

            Message message = createTextMessage(
                    "C1",
                    "C2",
                    "Merhaba"
            );

            assertThrows(
                    IllegalStateException.class,
                    () -> manager.getMessageSender().send(message)
            );

            assertThrows(
                    IllegalStateException.class,
                    manager.getMessageReceiver()::receive
            );

            assertEquals(SessionState.DISCONNECTED, manager.getState());
            assertTrue(manager.getSession().isEmpty());
        }
    }

    private ClientSessionManager createManager() {

        return new ClientSessionManager(
                new TcpClient(protocol),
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

    private void completeHandshake(Socket socket) throws IOException {

        socket.setSoTimeout(3000);

        Message hello = readMessage(socket);

        assertEquals(MessageType.HELLO, hello.getType());

        sendWelcome(socket);
    }

    private void sendWelcome(Socket socket) throws IOException {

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

    private Message readMessage(Socket socket) throws IOException {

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
}