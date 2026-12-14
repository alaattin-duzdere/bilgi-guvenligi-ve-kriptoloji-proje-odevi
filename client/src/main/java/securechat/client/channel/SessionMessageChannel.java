package securechat.client.channel;

import securechat.protocol.Message;

import java.io.IOException;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;

public final class SessionMessageChannel
        implements MessageSender, MessageReceiver {

    private final Supplier<MessageChannel> channelProvider;

    public SessionMessageChannel(
            Supplier<MessageChannel> channelProvider
    ) {
        this.channelProvider = Objects.requireNonNull(channelProvider);
    }

    @Override
    public void send(Message message) throws IOException {
        MessageChannel channel = requireActiveChannel();

        Objects.requireNonNull(message);

        channel.send(message);
    }

    @Override
    public Optional<Message> receive() throws IOException {
        return requireActiveChannel().receive();
    }

    private MessageChannel requireActiveChannel() {
        MessageChannel channel = channelProvider.get();

        if (channel == null || !channel.isOpen()) {
            throw new IllegalStateException(
                    "Aktif iletişim kanalı bulunamadı"
            );
        }

        return channel;
    }
}