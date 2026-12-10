package securechat.client.channel;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import securechat.client.net.TcpClient;
import securechat.codec.Codec;
import securechat.codec.JavaSerializationCodec;
import securechat.crypto.CommunicationMode;
import securechat.framing.FrameProtocol;
import securechat.framing.LengthPrefixedFrameProtocol;
import securechat.protocol.Message;
import securechat.protocol.MessageType;

import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.*;

class ClientMessageChannelTest {

    @Test
    @Timeout(10)
    void shouldSendAndReceiveMessage() throws Exception {

        FrameProtocol protocol =
                new LengthPrefixedFrameProtocol();

        Codec codec = new JavaSerializationCodec();

        try (var executor =
                     Executors.newVirtualThreadPerTaskExecutor();
             ServerSocket server = new ServerSocket(0);
             TcpClient client = new TcpClient(protocol)) {

            var serverTask = executor.submit(() -> {
                try (Socket socket = server.accept()) {

                    socket.setSoTimeout(3000);

                    byte[] data = protocol
                            .read(socket.getInputStream())
                            .orElseThrow();

                    Message message =
                            codec.decode(data, Message.class);

                    protocol.write(
                            socket.getOutputStream(),
                            codec.encode(message)
                    );
                }

                return null;
            });

            client.connect("127.0.0.1", server.getLocalPort());

            try (ClientMessageChannel channel =
                         new ClientMessageChannel(client, codec)) {

                Message sent = new Message(
                        MessageType.TEXT_MESSAGE,
                        CommunicationMode.INSECURE,
                        "C1",
                        "C2",
                        "Merhaba".getBytes(StandardCharsets.UTF_8)
                );

                sent.setSenderName("Emirhan");

                channel.send(sent);

                var response = channel.receive();

                serverTask.get();

                Message received = response.orElseThrow(
                        () -> new AssertionError("Sunucudan yanıt alınamadı")
                );

                assertEquals(sent.getType(), received.getType());
                assertEquals(sent.getMode(), received.getMode());
                assertEquals(sent.getSenderId(), received.getSenderId());
                assertEquals(sent.getSenderName(), received.getSenderName());
                assertEquals(sent.getReceiverId(), received.getReceiverId());
                assertEquals(sent.getTimestamp(), received.getTimestamp());
                assertArrayEquals(sent.getPayload(), received.getPayload());

                serverTask.get();
            }
        }
    }
}