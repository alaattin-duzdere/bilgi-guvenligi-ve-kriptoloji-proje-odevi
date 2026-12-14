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

import java.net.ServerSocket;
import java.net.Socket;
import java.util.Map;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.*;

class ClientSessionManagerTest {

    @Test
    @Timeout(10)
    void shouldConnectAndCompleteHandshake() throws Exception {

        FrameProtocol protocol = new LengthPrefixedFrameProtocol();
        Codec codec = new JavaSerializationCodec();

        try (var executor = Executors.newVirtualThreadPerTaskExecutor();
             ServerSocket server = new ServerSocket(0);
             ClientSessionManager manager = new ClientSessionManager(
                     new TcpClient(protocol),
                     codec,
                     Map.of(
                             CommunicationMode.INSECURE,
                             new InsecureHandshake()
                     ))) {

            var serverTask = executor.submit(() -> {
                try (Socket socket = server.accept()) {

                    socket.setSoTimeout(3000);

                    byte[] data = protocol
                            .read(socket.getInputStream())
                            .orElseThrow();

                    Message hello = codec.decode(data, Message.class);

                    assertEquals(MessageType.HELLO, hello.getType());
                    assertEquals(CommunicationMode.INSECURE, hello.getMode());
                    assertEquals(Identities.SERVER, hello.getReceiverId());
                    assertNull(hello.getKexMethod());

                    String clientId = "C1";

                    WelcomePayload welcomePayload =
                            new WelcomePayload(clientId, "Emirhan");

                    Message welcome = new Message(
                            MessageType.WELCOME,
                            CommunicationMode.INSECURE,
                            Identities.SERVER,
                            clientId,
                            codec.encode(welcomePayload)
                    );

                    protocol.write(
                            socket.getOutputStream(),
                            codec.encode(welcome)
                    );
                }

                return null;
            });

            ClientSession session = manager.connect(
                    "127.0.0.1",
                    server.getLocalPort(),
                    "Emirhan",
                    CommunicationMode.INSECURE,
                    null
            );

            serverTask.get();

            assertEquals("C1", session.clientId());
            assertEquals("Emirhan", session.displayName());
            assertEquals(SessionState.CONNECTED, manager.getState());
            assertTrue(manager.getSession().isPresent());
        }
    }

    @Test
    @Timeout(10)
    void shouldClearSessionWhenDisconnected() throws Exception {

        FrameProtocol protocol = new LengthPrefixedFrameProtocol();
        Codec codec = new JavaSerializationCodec();

        try (var executor = Executors.newVirtualThreadPerTaskExecutor();
             ServerSocket server = new ServerSocket(0);
             ClientSessionManager manager = new ClientSessionManager(
                     new TcpClient(protocol),
                     codec,
                     Map.of(
                             CommunicationMode.INSECURE,
                             new InsecureHandshake()
                     ))) {

            var serverTask = executor.submit(() -> {
                try (Socket socket = server.accept()) {

                    socket.setSoTimeout(3000);

                    protocol.read(socket.getInputStream()).orElseThrow();

                    WelcomePayload welcomePayload =
                            new WelcomePayload("C1", "Emirhan");

                    Message welcome = new Message(
                            MessageType.WELCOME,
                            CommunicationMode.INSECURE,
                            Identities.SERVER,
                            "C1",
                            codec.encode(welcomePayload)
                    );

                    protocol.write(
                            socket.getOutputStream(),
                            codec.encode(welcome)
                    );
                }

                return null;
            });

            manager.connect(
                    "127.0.0.1",
                    server.getLocalPort(),
                    "Emirhan",
                    CommunicationMode.INSECURE,
                    null
            );

            serverTask.get();

            assertEquals(SessionState.CONNECTED, manager.getState());

            manager.disconnect();

            assertEquals(SessionState.DISCONNECTED, manager.getState());
            assertTrue(manager.getSession().isEmpty());
        }
    }

    @Test
    void shouldRemainDisconnectedWhenModeIsNull() throws Exception {

        try (ClientSessionManager manager = new ClientSessionManager(
                new TcpClient(new LengthPrefixedFrameProtocol()),
                new JavaSerializationCodec(),
                Map.of(
                        CommunicationMode.INSECURE,
                        new InsecureHandshake()
                )
        )) {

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
                new TcpClient(new LengthPrefixedFrameProtocol()),
                new JavaSerializationCodec(),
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

        try (ClientSessionManager manager = new ClientSessionManager(
                new TcpClient(new LengthPrefixedFrameProtocol()),
                new JavaSerializationCodec(),
                Map.of(
                        CommunicationMode.INSECURE,
                        new InsecureHandshake()
                )
        )) {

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
}