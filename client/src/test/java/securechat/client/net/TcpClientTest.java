package securechat.client.net;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import securechat.framing.FrameProtocol;
import securechat.framing.LengthPrefixedFrameProtocol;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@Timeout(10)
class TcpClientTest {

    private final FrameProtocol protocol =
            new LengthPrefixedFrameProtocol();

    @Test
    void shouldSendAndReceiveData() throws Exception {

        try (ServerSocket server = new ServerSocket(0);
             var executor = Executors.newVirtualThreadPerTaskExecutor();
             TcpClient client = new TcpClient(protocol)) {

            var serverTask = executor.submit(() -> {
                try (Socket socket = server.accept()) {

                    byte[] received = protocol
                            .read(socket.getInputStream())
                            .orElseThrow();

                    protocol.write(
                            socket.getOutputStream(),
                            received
                    );
                }

                return null;
            });

            client.connect("127.0.0.1", server.getLocalPort());

            assertTrue(client.isConnected());

            byte[] sent = "Merhaba"
                    .getBytes(StandardCharsets.UTF_8);

            client.send(sent);

            byte[] received = client.receive().orElseThrow();

            assertArrayEquals(sent, received);

            serverTask.get(3, TimeUnit.SECONDS);

            client.close();

            assertFalse(client.isConnected());
        }
    }

    @Test
    void shouldInitiallyBeDisconnected() throws Exception {

        try (TcpClient client = new TcpClient(protocol)) {
            assertFalse(client.isConnected());
        }
    }

    @Test
    void shouldRejectSendWhenDisconnected() throws Exception {

        try (TcpClient client = new TcpClient(protocol)) {

            assertThrows(
                    IllegalStateException.class,
                    () -> client.send(new byte[]{1, 2, 3})
            );
        }
    }

    @Test
    void shouldRejectReceiveWhenDisconnected() throws Exception {

        try (TcpClient client = new TcpClient(protocol)) {

            assertThrows(
                    IllegalStateException.class,
                    client::receive
            );
        }
    }

    @Test
    void shouldCloseConnection() throws Exception {

        try (ServerSocket server = new ServerSocket(0);
             TcpClient client = new TcpClient(protocol)) {

            client.connect("127.0.0.1", server.getLocalPort());

            try (Socket peer = server.accept()) {

                peer.setSoTimeout(3000);

                assertTrue(client.isConnected());

                client.close();

                assertFalse(client.isConnected());
                assertEquals(-1, peer.getInputStream().read());
            }
        }
    }

    @Test
    void shouldAllowRepeatedClose() throws Exception {

        try (ServerSocket server = new ServerSocket(0);
             TcpClient client = new TcpClient(protocol)) {

            client.connect("127.0.0.1", server.getLocalPort());

            try (Socket peer = server.accept()) {

                client.close();

                assertDoesNotThrow(client::close);
                assertFalse(client.isConnected());
            }
        }
    }

    @Test
    void shouldReconnectAfterClose() throws Exception {

        try (ServerSocket server = new ServerSocket(0);
             TcpClient client = new TcpClient(protocol)) {

            client.connect("127.0.0.1", server.getLocalPort());

            try (Socket firstPeer = server.accept()) {
                assertTrue(client.isConnected());
                client.close();
            }

            assertFalse(client.isConnected());

            client.connect("127.0.0.1", server.getLocalPort());

            try (Socket secondPeer = server.accept()) {

                secondPeer.setSoTimeout(3000);

                assertTrue(client.isConnected());

                byte[] payload = "Yeni bağlantı"
                        .getBytes(StandardCharsets.UTF_8);

                client.send(payload);

                byte[] received = protocol
                        .read(secondPeer.getInputStream())
                        .orElseThrow();

                assertArrayEquals(payload, received);
            }
        }
    }

    @Test
    void shouldRejectConcurrentConnectionAttempts()
            throws Exception {

        CountDownLatch start = new CountDownLatch(1);

        try (ServerSocket server = new ServerSocket(0);
             var executor = Executors.newVirtualThreadPerTaskExecutor();
             TcpClient client = new TcpClient(protocol)) {

            var first = executor.submit(() -> {

                start.await();

                try {
                    client.connect(
                            "127.0.0.1",
                            server.getLocalPort()
                    );

                    return true;

                } catch (IllegalStateException e) {
                    return false;
                }
            });

            var second = executor.submit(() -> {

                start.await();

                try {
                    client.connect(
                            "127.0.0.1",
                            server.getLocalPort()
                    );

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

            assertNotEquals(firstConnected, secondConnected);
            assertTrue(client.isConnected());
        }
    }

    @Test
    void shouldUnblockReceiveWhenConnectionCloses()
            throws Exception {

        CountDownLatch readStarted = new CountDownLatch(1);

        FrameProtocol observedProtocol = new FrameProtocol() {

            @Override
            public Optional<byte[]> read(InputStream in)
                    throws IOException {

                readStarted.countDown();

                return protocol.read(in);
            }

            @Override
            public void write(OutputStream out, byte[] payload)
                    throws IOException {

                protocol.write(out, payload);
            }
        };

        try (ServerSocket server = new ServerSocket(0);
             var executor = Executors.newVirtualThreadPerTaskExecutor();
             TcpClient client = new TcpClient(observedProtocol)) {

            client.connect("127.0.0.1", server.getLocalPort());

            try (Socket peer = server.accept()) {

                var receiveTask = executor.submit(() ->
                        assertThrows(
                                IOException.class,
                                client::receive
                        )
                );

                assertTrue(
                        readStarted.await(3, TimeUnit.SECONDS)
                );

                client.close();

                receiveTask.get(3, TimeUnit.SECONDS);

                assertFalse(client.isConnected());
            }
        }
    }

    @Test
    void shouldNotRedirectOldWriteToNewConnection()
            throws Exception {

        CountDownLatch writeStarted = new CountDownLatch(1);
        CountDownLatch continueWrite = new CountDownLatch(1);

        FrameProtocol delayedProtocol = new FrameProtocol() {

            @Override
            public Optional<byte[]> read(InputStream in)
                    throws IOException {

                return protocol.read(in);
            }

            @Override
            public void write(OutputStream out, byte[] payload)
                    throws IOException {

                writeStarted.countDown();

                try {
                    if (!continueWrite.await(
                            3, TimeUnit.SECONDS)) {

                        throw new IOException(
                                "Yazma bekleme süresi doldu"
                        );
                    }

                } catch (InterruptedException e) {

                    Thread.currentThread().interrupt();

                    throw new IOException(e);
                }

                protocol.write(out, payload);
            }
        };

        try (ServerSocket server = new ServerSocket(0);
             var executor = Executors.newVirtualThreadPerTaskExecutor();
             TcpClient client = new TcpClient(delayedProtocol)) {

            client.connect("127.0.0.1", server.getLocalPort());

            try (Socket firstPeer = server.accept()) {

                var oldWrite = executor.submit(() ->
                        assertThrows(
                                IOException.class,
                                () -> client.send(new byte[]{1})
                        )
                );

                try {
                    assertTrue(
                            writeStarted.await(
                                    3, TimeUnit.SECONDS
                            )
                    );

                    client.close();

                    client.connect(
                            "127.0.0.1",
                            server.getLocalPort()
                    );

                    try (Socket secondPeer = server.accept()) {

                        secondPeer.setSoTimeout(3000);

                        continueWrite.countDown();

                        oldWrite.get(3, TimeUnit.SECONDS);

                        byte[] newPayload = {2, 3, 4};

                        client.send(newPayload);

                        byte[] received = protocol
                                .read(secondPeer.getInputStream())
                                .orElseThrow();

                        assertArrayEquals(newPayload, received);

                        assertTrue(client.isConnected());
                    }

                } finally {
                    continueWrite.countDown();
                }
            }
        }
    }
}