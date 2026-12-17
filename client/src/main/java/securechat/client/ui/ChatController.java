package securechat.client.ui;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.*;
import javafx.scene.shape.Circle;
import javafx.stage.FileChooser;
import javafx.util.Duration;

import securechat.client.ChatClient;
import securechat.client.conversation.*;
import securechat.client.session.ClientSession;
import securechat.client.session.SessionState;
import securechat.crypto.CommunicationMode;
import securechat.crypto.KeyExchangeMethod;

import java.awt.Desktop;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

public final class ChatController {

    @FXML
    private VBox connectionPanel, messageContainer, emptyChatPane;

    @FXML
    private Button toggleConnectionPanelButton, connectButton,
            disconnectButton, copyClientIdButton, newConversationButton,
            sendMessageButton, sendFileButton;

    @FXML
    private TextField hostField, portField, displayNameField,
            clientIdField, receiverIdField, messageField;

    @FXML
    private ComboBox<CommunicationMode> communicationModeBox;

    @FXML
    private ComboBox<KeyExchangeMethod> keyExchangeBox;

    @FXML
    private ComboBox<String> aesImplementationBox;

    @FXML
    private Label connectionStatusLabel, sessionIdLabel,
            activeModeLabel, activeKeyExchangeLabel, activeAesLabel,
            chatTitleLabel, chatPeerIdLabel;

    @FXML
    private Circle connectionStatusIndicator;

    @FXML
    private ListView<Conversation> conversationList;

    @FXML
    private ScrollPane messageScrollPane;

    private final ConversationManager conversations = new ConversationManager();

    private ChatClient client;
    private ClientSession session;
    private boolean busy, sending, refreshing;
    private volatile boolean closing;
    private long generation;
    private Timeline monitor;

    private static final DateTimeFormatter TIME =
            DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault());

    @FXML
    private void initialize() {
        connectionPanel.managedProperty().bind(connectionPanel.visibleProperty());
        toggleConnectionPanelButton.setOnAction(e ->
                connectionPanel.setVisible(!connectionPanel.isVisible()));

        communicationModeBox.getItems().setAll(CommunicationMode.values());
        communicationModeBox.setValue(CommunicationMode.SECURE);

        keyExchangeBox.getItems().setAll(KeyExchangeMethod.values());
        keyExchangeBox.setValue(KeyExchangeMethod.RSA_2048);

        aesImplementationBox.getItems().setAll("Kütüphanesiz", "Kütüphaneli");
        aesImplementationBox.setValue("Kütüphanesiz");

        communicationModeBox.valueProperty().addListener(
                (observable, oldValue, newValue) -> updateControls());

        connectButton.setOnAction(e -> connect());
        disconnectButton.setOnAction(e -> disconnect());

        copyClientIdButton.setOnAction(e -> {
            ClipboardContent content = new ClipboardContent();
            content.putString(clientIdField.getText());
            Clipboard.getSystemClipboard().setContent(content);
        });

        newConversationButton.setOnAction(e -> newConversation());
        receiverIdField.setOnAction(e -> newConversation());
        sendMessageButton.setOnAction(e -> send(null));
        messageField.setOnAction(e -> send(null));

        sendFileButton.setOnAction(e -> {
            FileChooser chooser = new FileChooser();
            chooser.setTitle("PDF seç");
            chooser.getExtensionFilters().add(
                    new FileChooser.ExtensionFilter("PDF", "*.pdf", "*.PDF"));

            var file = chooser.showOpenDialog(sendFileButton.getScene().getWindow());

            if (file != null) {
                send(file.toPath());
            }
        });

        conversationList.setCellFactory(list -> new ListCell<>() {
            @Override
            protected void updateItem(Conversation item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null
                        ? null
                        : item.getPeerName() + (item.getUnreadCount() > 0
                        ? " (" + item.getUnreadCount() + ")" : ""));
            }
        });

        conversationList.getSelectionModel().selectedItemProperty()
                .addListener((observable, oldValue, newValue) -> {
                    if (!refreshing && newValue != null) {
                        conversations.selectConversation(newValue.getPeerId());
                        refreshChat();
                    }
                });

        monitor = new Timeline(new KeyFrame(Duration.millis(300), e -> {
            if (client != null && !busy && client.getState() == SessionState.DISCONNECTED) {
                reset();
            }
        }));

        monitor.setCycleCount(Timeline.INDEFINITE);
        monitor.play();
        updateControls();
    }

    private void connect() {
        if (client != null || busy) {
            return;
        }

        String host = hostField.getText().strip();
        String name = displayNameField.getText().strip();

        int port;
        try {
            port = Integer.parseInt(portField.getText().strip());
        } catch (NumberFormatException e) {
            showError("Port numarası bir tam sayı olmalıdır");
            return;
        }

        if (host.isBlank() || name.isBlank()) {
            showError("Sunucu adresi ve kullanıcı adı boş olamaz");
            return;
        }

        CommunicationMode mode = communicationModeBox.getValue();
        KeyExchangeMethod kex = mode == CommunicationMode.SECURE
                ? keyExchangeBox.getValue() : null;
        String aes = aesImplementationBox.getValue();
        long id = ++generation;

        try {
            client = ChatClientFactory.create(
                    "Kütüphaneli".equals(aes),
                    Path.of(System.getProperty("user.home"), "SecureChat", "downloads"),

                    message -> onUi(id, () -> receive(new ConversationMessage(
                            message.senderId(),
                            message.senderName(),
                            message.text(),
                            null,
                            message.timestamp(),
                            false
                    ))),

                    file -> onUi(id, () -> receive(new ConversationMessage(
                            file.senderId(),
                            file.senderName(),
                            null,
                            file.filePath(),
                            file.timestamp(),
                            false
                    ))),

                    error -> onUi(id, () -> showError(error.message())),
                    error -> onUi(id, () -> showError(error.getMessage()))
            );
        } catch (RuntimeException e) {
            showError(e.getMessage());
            return;
        }

        ChatClient current = client;
        busy = true;
        updateControls();
        status("Bağlanılıyor...", "#EAB308");

        background(() -> {
            ClientSession result = current.connect(host, port, name, mode, kex);

            if (closing) {
                current.disconnect();
            }

            return result;
        }, result -> {
            busy = false;

            if (current.getState() != SessionState.CONNECTED) {
                reset();
                return;
            }

            session = result;
            clientIdField.setText(result.clientId());
            sessionIdLabel.setText("İstemci ID: " + result.clientId());
            activeModeLabel.setText("İletişim modu: " + mode);
            activeKeyExchangeLabel.setText("Anahtar değişimi: " + (kex == null ? "-" : kex));
            activeAesLabel.setText("AES: " + (kex == null ? "-" : aes));

            status(
                    mode == CommunicationMode.SECURE
                            ? "Şifreli bağlantı" : "Şifrelenmemiş bağlantı",
                    mode == CommunicationMode.SECURE ? "#22C55E" : "#F97316"
            );

            updateControls();
        }, error -> {
            reset();
            showError("Bağlantı kurulamadı: " + error.getMessage());
        });
    }

    private void disconnect() {
        if (client == null || busy) {
            return;
        }

        ChatClient current = client;
        busy = true;
        ++generation;

        updateControls();
        status("Bağlantı kesiliyor...", "#EAB308");

        background(() -> {
            current.disconnect();

            if (!current.awaitTermination(java.time.Duration.ofSeconds(5))) {
                throw new IllegalStateException("Mesaj dinleyicisi zamanında sonlanmadı");
            }

            return null;
        }, result -> reset(), error -> {
            reset();
            showError(error.getMessage());
        });
    }

    private void newConversation() {
        if (session == null || busy) {
            return;
        }

        String peer = receiverIdField.getText().strip();

        if (peer.isBlank() || peer.equals(session.clientId())) {
            showError("Geçerli bir alıcı ID'si girin");
            return;
        }

        conversations.selectConversation(peer);
        receiverIdField.clear();
        refreshChat();
    }

    private void receive(ConversationMessage message) {
        conversations.addIncomingMessage(message);
        refreshChat();
    }

    private void send(Path file) {
        var active = conversations.getActiveConversation().orElse(null);

        if (active == null || session == null || busy || sending) {
            return;
        }

        String text = file == null ? messageField.getText() : null;

        if (file == null && text.isBlank()) {
            return;
        }

        String peer = active.getPeerId();
        ChatClient current = client;
        ClientSession sender = session;
        long id = generation;

        sending = true;
        updateControls();

        background(() -> {
            if (file == null) {
                current.sendText(peer, text);
            } else {
                current.sendFile(peer, file);
            }

            return new ConversationMessage(
                    sender.clientId(),
                    sender.displayName(),
                    text,
                    file,
                    System.currentTimeMillis(),
                    true
            );
        }, message -> {
            if (id != generation) {
                return;
            }

            sending = false;
            conversations.addOutgoingMessage(peer, message);

            if (file == null && text.equals(messageField.getText())) {
                messageField.clear();
            }

            refreshChat();
        }, error -> {
            if (id != generation) {
                return;
            }

            sending = false;
            updateControls();
            showError("Gönderilemedi: " + error.getMessage());
        });
    }

    private void refreshChat() {
        var active = conversations.getActiveConversation().orElse(null);

        refreshing = true;
        conversationList.getItems().setAll(conversations.getConversations());

        if (active != null) {
            conversationList.getSelectionModel().select(active);
        }

        conversationList.refresh();
        refreshing = false;

        messageContainer.getChildren().clear();
        emptyChatPane.setVisible(active == null);
        chatTitleLabel.setText(active == null ? "Sohbet seçilmedi" : active.getPeerName());
        chatPeerIdLabel.setText(active == null ? "" : active.getPeerId());

        if (active != null) {
            for (ConversationMessage message : active.getMessages()) {
                VBox bubble = new VBox(5);

                bubble.getStyleClass().addAll(
                        "message-bubble",
                        message.outgoing() ? "outgoing-bubble" : "incoming-bubble"
                );

                bubble.setMaxWidth(420);

                if (message.isFile()) {
                    Button open = new Button("PDF · " + message.filePath().getFileName());
                    open.setWrapText(true);

                    open.setOnAction(e -> background(() -> {
                        Desktop.getDesktop().open(message.filePath().toFile());
                        return null;
                    }, result -> {}, error ->
                            showError("Dosya açılamadı: " + error.getMessage())));

                    bubble.getChildren().add(open);
                } else {
                    Label body = new Label(message.text());
                    body.setWrapText(true);
                    bubble.getChildren().add(body);
                }

                Label time = new Label(TIME.format(Instant.ofEpochMilli(message.timestamp())));
                time.getStyleClass().add("secondary-text");
                bubble.getChildren().add(time);

                HBox row = new HBox(bubble);
                row.setAlignment(message.outgoing() ? Pos.CENTER_RIGHT : Pos.CENTER_LEFT);
                messageContainer.getChildren().add(row);
            }

            Platform.runLater(() -> messageScrollPane.setVvalue(1));
        }

        updateControls();
    }

    private void updateControls() {
        boolean connected = session != null && !busy;
        boolean locked = client != null || busy;
        boolean insecure = communicationModeBox.getValue() == CommunicationMode.INSECURE;
        boolean canSend = connected && !sending && conversations.getActiveConversation().isPresent();

        hostField.setDisable(locked);
        portField.setDisable(locked);
        displayNameField.setDisable(locked);
        communicationModeBox.setDisable(locked);

        keyExchangeBox.setDisable(locked || insecure);
        aesImplementationBox.setDisable(locked || insecure);

        connectButton.setDisable(locked);
        disconnectButton.setDisable(!connected);
        copyClientIdButton.setDisable(!connected);
        receiverIdField.setDisable(!connected);
        newConversationButton.setDisable(!connected);

        messageField.setDisable(!canSend);
        sendMessageButton.setDisable(!canSend);
        sendFileButton.setDisable(!canSend);
    }

    private void reset() {
        ++generation;
        client = null;
        session = null;
        busy = false;
        sending = false;

        conversations.clear();
        clientIdField.clear();
        receiverIdField.clear();
        messageField.clear();

        sessionIdLabel.setText("İstemci ID: -");
        activeModeLabel.setText("İletişim modu: -");
        activeKeyExchangeLabel.setText("Anahtar değişimi: -");
        activeAesLabel.setText("AES: -");

        status("Bağlantı yok", "#969696");
        refreshChat();
    }

    private void status(String text, String color) {
        connectionStatusLabel.setText(text);
        connectionStatusIndicator.setStyle("-fx-fill: " + color + ";");
    }

    private void onUi(long id, Runnable action) {
        Platform.runLater(() -> {
            if (!closing && id == generation) {
                action.run();
            }
        });
    }

    private <T> void background(
            Callable<T> work,
            Consumer<T> success,
            Consumer<Throwable> failure
    ) {
        Task<T> task = new Task<>() {
            @Override
            protected T call() throws Exception {
                return work.call();
            }
        };

        task.setOnSucceeded(e -> {
            if (!closing) {
                success.accept(task.getValue());
            }
        });

        task.setOnFailed(e -> {
            if (!closing) {
                failure.accept(task.getException());
            }
        });

        Thread.ofPlatform().daemon(true).start(task);
    }

    private void showError(String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle("Hata");
        alert.setHeaderText(null);
        alert.setContentText(message == null ? "Beklenmeyen bir hata oluştu" : message);
        alert.initOwner(connectButton.getScene().getWindow());
        alert.show();
    }

    public void shutdown() {
        closing = true;
        ++generation;
        monitor.stop();

        ChatClient current = client;

        if (current != null) {
            Thread.startVirtualThread(() -> {
                try {
                    current.disconnect();
                } catch (Exception e) {
                    System.err.println(e.getMessage());
                }
            });
        }
    }
}