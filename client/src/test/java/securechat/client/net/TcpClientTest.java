package securechat.client.net;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import securechat.framing.FrameProtocol;
import securechat.framing.LengthPrefixedFrameProtocol;

import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.*;

class TcpClientTest {

    @Test
    @Timeout(10)
    void shouldSendAndReceiveData() throws Exception {

        FrameProtocol protocol =
                new LengthPrefixedFrameProtocol();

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

            serverTask.get();

            client.close();

            assertFalse(client.isConnected());
        }
    }
}