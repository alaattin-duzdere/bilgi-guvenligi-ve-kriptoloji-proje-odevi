package securechat.client.handshake;

import securechat.client.channel.MessageChannel;
import securechat.crypto.KeyExchangeMethod;

import java.io.IOException;

public interface ClientHandshake {

    MessageChannel perform(
            MessageChannel channel,
            KeyExchangeMethod kexMethod
    ) throws IOException;
}