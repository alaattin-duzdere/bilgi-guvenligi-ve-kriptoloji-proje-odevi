package securechat.client.listener;

import securechat.client.channel.MessageReceiver;
import securechat.protocol.Message;

import java.io.IOException;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;

public final class MessageListener implements Runnable {

    private final MessageReceiver receiver;
    private final Consumer<Message> messageHandler;
    private final Consumer<Exception> errorHandler;
    private final Runnable disconnectHandler;

    public MessageListener(
            MessageReceiver receiver,
            Consumer<Message> messageHandler,
            Consumer<Exception> errorHandler,
            Runnable disconnectHandler) {

        this.receiver = Objects.requireNonNull(receiver);
        this.messageHandler = Objects.requireNonNull(messageHandler);
        this.errorHandler = Objects.requireNonNull(errorHandler);
        this.disconnectHandler = Objects.requireNonNull(disconnectHandler);
    }

    @Override
    public void run() {

        try {
            while (!Thread.currentThread().isInterrupted()) {

                Optional<Message> message = receiver.receive();

                if (message.isEmpty()) {
                    break;
                }

                messageHandler.accept(message.get());
            }

        } catch (IOException | RuntimeException e) {

            if (!Thread.currentThread().isInterrupted()) {
                errorHandler.accept(e);
            }

        } finally {
            disconnectHandler.run();
        }
    }
}