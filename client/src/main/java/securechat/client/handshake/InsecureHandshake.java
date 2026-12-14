package securechat.client.handshake;

import securechat.client.channel.MessageChannel;
import securechat.crypto.KeyExchangeMethod;

public final class InsecureHandshake implements ClientHandshake {

    @Override
    public MessageChannel perform(
            MessageChannel channel,
            KeyExchangeMethod kexMethod
    ) {
        return channel;
    }
}
