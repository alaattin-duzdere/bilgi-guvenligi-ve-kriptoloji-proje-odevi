package securechat.client;

import securechat.client.dispatch.MessageDispatcher;
import securechat.client.listener.MessageListener;
import securechat.client.listener.MessageListenerManager;
import securechat.client.messaging.TextMessageService;
import securechat.client.session.ClientSession;
import securechat.client.session.ClientSessionManager;
import securechat.client.session.SessionState;
import securechat.crypto.CommunicationMode;
import securechat.crypto.KeyExchangeMethod;

import java.io.IOException;
import java.time.Duration;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;

public final class ChatClient implements AutoCloseable {

    private final ClientSessionManager sessionManager;
    private final MessageListenerManager listenerManager;
    private final TextMessageService textMessageService;
    private final MessageDispatcher dispatcher;
    private final Consumer<Exception> errorHandler;

    public ChatClient(
            ClientSessionManager sessionManager,
            MessageDispatcher dispatcher,
            Consumer<Exception> errorHandler
    ) {
        this.sessionManager = Objects.requireNonNull(sessionManager);
        this.dispatcher = Objects.requireNonNull(dispatcher);
        this.errorHandler = Objects.requireNonNull(errorHandler);

        this.listenerManager = new MessageListenerManager();

        this.textMessageService = new TextMessageService(
                sessionManager.getMessageSender()
        );
    }

    public synchronized ClientSession connect(
            String host,
            int port,
            String displayName,
            CommunicationMode mode,
            KeyExchangeMethod kexMethod
    ) throws IOException {

        if (listenerManager.isRunning()) {
            throw new IllegalStateException(
                    "Önceki mesaj dinleyicisi henüz sonlanmadı"
            );
        }

        ClientSession session = sessionManager.connect(
                host,
                port,
                displayName,
                mode,
                kexMethod
        );

        try {
            MessageListener listener = new MessageListener(
                    sessionManager.getMessageReceiver(),
                    dispatcher::dispatch,
                    errorHandler,
                    this::handleDisconnect
            );

            listenerManager.start(listener);

            return session;

        } catch (RuntimeException e) {

            try {
                sessionManager.disconnect();
            } catch (IOException closeException) {
                e.addSuppressed(closeException);
            }

            throw e;
        }
    }

    public void sendText(String receiverId, String text)
            throws IOException {

        textMessageService.sendText(receiverId, text);
    }

    private void handleDisconnect() {

        try {
            sessionManager.disconnect();

        } catch (IOException e) {
            errorHandler.accept(e);
        }
    }

    public synchronized void disconnect() throws IOException {

        listenerManager.requestStop();

        sessionManager.disconnect();
    }

    public boolean awaitTermination(Duration timeout)
            throws InterruptedException {

        return listenerManager.awaitTermination(timeout);
    }

    public SessionState getState() {
        return sessionManager.getState();
    }

    public Optional<ClientSession> getSession() {
        return sessionManager.getSession();
    }

    @Override
    public void close() throws IOException {
        disconnect();
    }
}