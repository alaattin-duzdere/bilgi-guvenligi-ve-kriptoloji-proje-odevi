package securechat.client.ui;

import securechat.client.ChatClient;
import securechat.client.conversation.ConversationMessage;
import securechat.client.session.ClientSession;
import securechat.client.session.SessionState;
import securechat.client.ui.controller.ConnectionPanelController.ConnectionSettings;
import securechat.client.ui.util.BackgroundTaskRunner;

import java.nio.file.Path;
import java.time.Duration;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

final class ClientConnectionCoordinator {

    private static final Logger LOGGER =
            Logger.getLogger(ClientConnectionCoordinator.class.getName());

    private static final Path DOWNLOAD_DIRECTORY =
            Path.of(System.getProperty("user.home"), "SecureChat", "downloads");

    private static final Duration TERMINATION_TIMEOUT = Duration.ofSeconds(5);

    private final BackgroundTaskRunner taskRunner;
    private final Consumer<ConversationMessage> onMessageReceived;
    private final Consumer<ConnectionSettings> onConnected;
    private final Runnable onDisconnected;
    private final Consumer<String> onError;

    private ChatClient client;
    private ClientSession session;
    private boolean busy;
    private volatile boolean closing;
    private long generation;

    ClientConnectionCoordinator(
            BackgroundTaskRunner taskRunner,
            Consumer<ConversationMessage> onMessageReceived,
            Consumer<ConnectionSettings> onConnected,
            Runnable onDisconnected,
            Consumer<String> onError
    ) {
        this.taskRunner = taskRunner;
        this.onMessageReceived = onMessageReceived;
        this.onConnected = onConnected;
        this.onDisconnected = onDisconnected;
        this.onError = onError;
    }

    void connect(ConnectionSettings settings) {
        if (isLocked() || closing) {
            return;
        }

        long id = ++generation;
        busy = true;

        try {
            client = createClient(settings, id);
            client.setOnConnectionLost(() -> onUi(id, this::reset));
        } catch (RuntimeException e) {
            reset();
            onError.accept(e.getMessage());
            return;
        }

        ChatClient current = client;

        taskRunner.run(() -> {
            ClientSession result = current.connect(
                    settings.host(),
                    settings.port(),
                    settings.displayName(),
                    settings.mode(),
                    settings.kexMethod()
            );

            if (closing) {
                current.disconnect();
            }

            return result;
        }, result -> {
            if (id != generation) {
                return;
            }

            if (current.getState() != SessionState.CONNECTED) {
                reset();
                return;
            }

            session = result;
            busy = false;
            onConnected.accept(settings);
        }, error -> {
            if (id != generation) {
                return;
            }

            reset();
            onError.accept("Bağlantı kurulamadı: " + error.getMessage());
        });
    }

    private ChatClient createClient(ConnectionSettings settings, long id) {
        return ChatClientFactory.create(
                "Kütüphaneli".equals(settings.aesImplementation()),
                DOWNLOAD_DIRECTORY,

                message -> onUi(id, () ->
                        onMessageReceived.accept(new ConversationMessage(
                                message.senderId(),
                                message.senderName(),
                                message.text(),
                                null,
                                message.timestamp(),
                                false
                        ))),

                file -> onUi(id, () ->
                        onMessageReceived.accept(new ConversationMessage(
                                file.senderId(),
                                file.senderName(),
                                null,
                                file.filePath(),
                                file.timestamp(),
                                false
                        ))),

                error -> onUi(id, () -> onError.accept(error.message())),
                error -> onUi(id, () -> onError.accept(error.getMessage()))
        );
    }

    void disconnect() {
        if (!isConnected()) {
            return;
        }

        ChatClient current = client;
        long id = ++generation;
        busy = true;

        taskRunner.run(() -> {
            current.disconnect();

            if (!current.awaitTermination(TERMINATION_TIMEOUT)) {
                throw new IllegalStateException(
                        "Mesaj dinleyicisi zamanında sonlanmadı"
                );
            }

            return null;
        }, result -> {
            if (id == generation) {
                reset();
            }
        }, error -> {
            if (id == generation) {
                reset();
                onError.accept(error.getMessage());
            }
        });
    }

    void sendText(
            String peerId,
            String text,
            Consumer<ConversationMessage> onSuccess,
            Runnable onFailure
    ) {
        if (!isConnected()) {
            onFailure.run();
            return;
        }

        ChatClient current = client;
        ClientSession sender = session;
        long id = generation;

        taskRunner.run(() -> {
            current.sendText(peerId, text);

            return new ConversationMessage(
                    sender.clientId(),
                    sender.displayName(),
                    text,
                    null,
                    System.currentTimeMillis(),
                    true
            );
        }, message -> {
            if (id == generation) {
                onSuccess.accept(message);
            }
        }, error -> {
            if (id == generation) {
                onFailure.run();
                onError.accept("Mesaj gönderilemedi: " + error.getMessage());
            }
        });
    }

    private void onUi(long id, Runnable action) {
        taskRunner.runOnUi(() -> {
            if (id == generation && !closing) {
                action.run();
            }
        });
    }

    private void reset() {
        ++generation;
        client = null;
        session = null;
        busy = false;
        onDisconnected.run();
    }

    boolean isConnected() {
        return session != null && !busy && !closing;
    }

    boolean isLocked() {
        return client != null || busy;
    }

    ChatClient getClient() {
        return client;
    }

    ClientSession getSession() {
        return session;
    }

    void shutdown() {
        closing = true;
        ++generation;

        ChatClient current = client;

        if (current != null) {
            Thread.startVirtualThread(() -> {
                try {
                    current.disconnect();
                } catch (Exception e) {
                    LOGGER.log(Level.WARNING, "Bağlantı kapatılamadı", e);
                }
            });
        }
    }
}