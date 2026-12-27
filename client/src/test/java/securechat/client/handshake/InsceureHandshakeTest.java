package securechat.client.handshake;

import org.junit.jupiter.api.Test;
import securechat.client.channel.MessageChannel;
import securechat.client.channel.PlainMessageChannel;
import securechat.client.net.TcpClient;
import securechat.codec.JavaSerializationCodec;
import securechat.framing.LengthPrefixedFrameProtocol;

import static org.junit.jupiter.api.Assertions.assertSame;

class InsecureHandshakeTest {

    @Test
    void shouldReturnOriginalChannel() throws Exception {

        try (MessageChannel channel = new PlainMessageChannel(
                new TcpClient(new LengthPrefixedFrameProtocol()),
                new JavaSerializationCodec()
        )) {

            ClientHandshake handshake = new InsecureHandshake();

            MessageChannel result = handshake.perform(channel, null);

            assertSame(channel, result);
        }
    }
}