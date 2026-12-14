package securechat.client.session;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import securechat.client.net.TcpClient;
import securechat.codec.Codec;
import securechat.codec.JavaSerializationCodec;
import securechat.crypto.CommunicationMode;
import securechat.framing.FrameProtocol;
import securechat.framing.LengthPrefixedFrameProtocol;
import securechat.protocol.Identities;
import securechat.protocol.Message;
import securechat.protocol.MessageType;
import securechat.protocol.WelcomePayload;

import java.net.ServerSocket;
import java.net.Socket;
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
                     new TcpClient(protocol), codec)) {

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
                    CommunicationMode.INSECURE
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
                     new TcpClient(protocol), codec)) {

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
                    CommunicationMode.INSECURE
            );

            serverTask.get();

            assertEquals(SessionState.CONNECTED, manager.getState());

            manager.disconnect();

            assertEquals(SessionState.DISCONNECTED, manager.getState());
            assertTrue(manager.getSession().isEmpty());
        }
    }

    @Test
    void shouldRemainDisconnectedWhenModeIsNull() {

        ClientSessionManager manager = new ClientSessionManager(
                new TcpClient(new LengthPrefixedFrameProtocol()),
                new JavaSerializationCodec()
        );

        assertThrows(
                NullPointerException.class,
                () -> manager.connect(
                        "127.0.0.1",
                        8080,
                        "Emirhan",
                        null
                )
        );

        assertEquals(SessionState.DISCONNECTED, manager.getState());
    }
}




