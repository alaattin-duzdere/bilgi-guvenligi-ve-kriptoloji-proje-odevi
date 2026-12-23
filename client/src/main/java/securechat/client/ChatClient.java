package securechat.client;

import securechat.client.dispatch.MessageDispatcher;
import securechat.client.listener.MessageListener;
import securechat.client.listener.MessageListenerManager;
import securechat.client.messaging.TextMessageService;
import securechat.client.session.ClientSession;
import securechat.client.session.ClientSessionManager;
import securechat.client.session.SessionState;
import securechat.client.transfer.FileTransferHandler;
import securechat.client.transfer.FileTransferService;
import securechat.codec.Codec;
import securechat.crypto.CommunicationMode;
import securechat.crypto.KeyExchangeMethod;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

public final class ChatClient implements AutoCloseable {

    private final ClientSessionManager sessionManager;
    private final MessageListenerManager listenerManager;
    private final TextMessageService textMessageService;
    private final MessageDispatcher dispatcher;
    private final Consumer<Exception> errorHandler;
    private final Codec codec;
    private final FileTransferHandler fileTransferHandler;

    private volatile Runnable onConnectionLost = () -> {};
    private volatile boolean disconnectRequested;

    public ChatClient(
            ClientSessionManager sessionManager,
            MessageDispatcher dispatcher,
            Consumer<Exception> errorHandler
    ) {
        this.sessionManager = Objects.requireNonNull(sessionManager);
        this.dispatcher = Objects.requireNonNull(dispatcher);
        this.errorHandler = Objects.requireNonNull(errorHandler);
        this.codec = null;
        this.fileTransferHandler = null;

        this.listenerManager = new MessageListenerManager();
        this.textMessageService = new TextMessageService(
                sessionManager.getMessageSender()
        );
    }

    public ChatClient(
            ClientSessionManager sessionManager,
            MessageDispatcher dispatcher,
            Consumer<Exception> errorHandler,
            Codec codec,
            FileTransferHandler fileTransferHandler
    ) {
        this.sessionManager = Objects.requireNonNull(sessionManager);
        this.dispatcher = Objects.requireNonNull(dispatcher);
        this.errorHandler = Objects.requireNonNull(errorHandler);
        this.codec = Objects.requireNonNull(codec);
        this.fileTransferHandler = Objects.requireNonNull(fileTransferHandler);

        this.listenerManager = new MessageListenerManager();
        this.textMessageService = new TextMessageService(
                sessionManager.getMessageSender()
        );
    }

    public void setOnConnectionLost(Runnable action) {
        this.onConnectionLost = Objects.requireNonNull(action);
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

        disconnectRequested = false;

        ClientSession session = sessionManager.connect(
                host, port, displayName, mode, kexMethod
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

    public void sendText(String receiverId, String text) throws IOException {
        textMessageService.sendText(receiverId, text);
    }

    public void sendFile(String receiverId, Path file) throws IOException {
        sendFile(receiverId, file, percentage -> {});
    }

    public void sendFile(
            String receiverId,
            Path file,
            IntConsumer progressListener
    ) throws IOException {

        if (codec == null) {
            throw new IllegalStateException("Dosya transferi yapılandırılmadı");
        }

        FileTransferService fileTransferService = new FileTransferService(
                sessionManager.getSessionBoundSender(), codec
        );

        fileTransferService.sendFile(receiverId, file, progressListener);
    }

    private void handleDisconnect() {
        IOException failure = null;

        try {
            sessionManager.disconnect();
        } catch (IOException e) {
            failure = e;
        }

        if (fileTransferHandler != null) {
            try {
                fileTransferHandler.close();
            } catch (IOException e) {
                if (failure == null) {
                    failure = e;
                } else {
                    failure.addSuppressed(e);
                }
            }
        }

        try {
            if (failure != null) {
                errorHandler.accept(failure);
            }
        } finally {
            if (!disconnectRequested) {
                onConnectionLost.run();
            }
        }
    }

    public synchronized void disconnect() throws IOException {
        disconnectRequested = true;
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