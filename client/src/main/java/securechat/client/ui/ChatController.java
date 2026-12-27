package securechat.client.ui;

import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Circle;

import securechat.client.conversation.Conversation;
import securechat.client.conversation.ConversationManager;
import securechat.client.conversation.ConversationMessage;
import securechat.client.session.ClientSession;
import securechat.client.ui.controller.ConnectionPanelController;
import securechat.client.ui.controller.ConnectionPanelController.ConnectionSettings;
import securechat.client.ui.controller.ConversationListController;
import securechat.client.ui.controller.FileTransferController;
import securechat.client.ui.controller.MessageAreaController;
import securechat.client.ui.util.BackgroundTaskRunner;
import securechat.crypto.CommunicationMode;

import java.awt.Desktop;
import java.nio.file.Path;
import java.util.Locale;

public final class ChatController {

    @FXML private ConnectionPanelController connectionPanelController;
    @FXML private ConversationListController conversationListController;
    @FXML private MessageAreaController messageAreaController;

    @FXML private StackPane settingsOverlay;
    @FXML private Button toggleConnectionPanelButton;
    @FXML private Button closeSettingsButton;
    @FXML private ToggleButton connectionSwitch;

    @FXML private Circle connectionStatusIndicator;
    @FXML private Label connectionStatusLabel;
    @FXML private Label userAvatar;
    @FXML private Label userNameLabel;
    @FXML private Label sessionIdLabel;
    @FXML private Label securityLabel;

    private FileTransferController fileTransferController;

    private final ConversationManager conversations = new ConversationManager();
    private final BackgroundTaskRunner taskRunner = new BackgroundTaskRunner();

    private final ClientConnectionCoordinator connection =
            new ClientConnectionCoordinator(
                    taskRunner,
                    this::receive,
                    this::showSession,
                    this::reset,
                    this::showError
            );

    @FXML
    private void initialize() {
        fileTransferController = messageAreaController.getFileTransferController();

        settingsOverlay.managedProperty().bind(settingsOverlay.visibleProperty());

        toggleConnectionPanelButton.setOnAction(e -> showSettings());
        closeSettingsButton.setOnAction(e -> settingsOverlay.setVisible(false));
        connectionSwitch.setOnAction(e -> toggleConnection());

        connectionPanelController.setOnConnect(this::connect);
        connectionPanelController.setOnDisconnect(this::disconnect);

        conversationListController.setOnNewConversation(this::newConversation);
        conversationListController.setOnConversationSelected(this::selectConversation);

        messageAreaController.setOnSend(this::send);
        messageAreaController.setOnSendText(this::sendText);
        messageAreaController.setOnSelectFiles(fileTransferController::selectFiles);
        messageAreaController.setOnFileOpen(this::openFile);

        fileTransferController.configure(
                taskRunner,
                this::addOutgoingMessage,
                this::showError,
                messageAreaController::setSendingFiles
        );

        status("Bağlı değil", "#969696");
        updateControls();
    }

    private void showSettings() {
        settingsOverlay.setVisible(true);
        settingsOverlay.toFront();
    }

    private void toggleConnection() {
        if (connection.isConnected()) {
            disconnect();
        } else {
            connectionSwitch.setSelected(false);
            showSettings();
        }
    }

    private void connect() {
        if (connection.isLocked()) {
            return;
        }

        try {
            ConnectionSettings settings = connectionPanelController.getSettings();

            status("Bağlanılıyor...", "#EAB308");
            connection.connect(settings);
            updateControls();

        } catch (RuntimeException e) {
            showError(e.getMessage());
        }
    }

    private void disconnect() {
        if (!connection.isConnected()) {
            return;
        }

        status("Bağlantı kesiliyor...", "#EAB308");
        connection.disconnect();
        updateControls();
    }

    private void showSession(ConnectionSettings settings) {
        ClientSession session = connection.getSession();
        String name = session.displayName();

        connectionPanelController.setClientId(session.clientId());

        userNameLabel.setText(name);
        sessionIdLabel.setText(session.clientId());

        userAvatar.setText(name.substring(0, name.offsetByCodePoints(0, 1))
                .toUpperCase(Locale.forLanguageTag("tr-TR")));

        String security = settings.mode() == CommunicationMode.SECURE
                ? "SECURE, " + settings.kexMethod().getDisplayName() + ", AES-128-GCM"
                : "INSECURE";

        securityLabel.setText(security);
        messageAreaController.setSecurityText(security);

        settingsOverlay.setVisible(false);

        status("Bağlı", "#4CCB62");
        updateControls();
    }

    private void newConversation(String peerId) {
        if (!connection.isConnected()) {
            return;
        }

        if (peerId.isBlank() || peerId.equals(connection.getSession().clientId())) {
            showError("Geçerli bir alıcı ID'si girin");
            return;
        }

        conversationListController.clearInput();
        selectConversation(peerId);
    }

    private void selectConversation(String peerId) {
        if (!connection.isConnected()) {
            return;
        }

        Conversation active = conversations.selectConversation(peerId);

        messageAreaController.showConversation(active);
        fileTransferController.setActivePeer(peerId);

        refreshConversationList();
        updateControls();
    }

    private void refreshConversationList() {
        conversationListController.refresh(
                conversations.getConversations(),
                conversations.getActiveConversation().orElse(null)
        );
    }

    private void receive(ConversationMessage message) {
        conversations.addIncomingMessage(message);

        messageAreaController.appendMessage(message.senderId(), message);

        conversations.getActiveConversation()
                .ifPresent(messageAreaController::showConversation);

        refreshConversationList();
    }

    private void addOutgoingMessage(String peerId, ConversationMessage message) {
        conversations.addOutgoingMessage(peerId, message);
        messageAreaController.appendMessage(peerId, message);
        refreshConversationList();
    }

    private void send() {
        if (!connection.isConnected()) {
            return;
        }

        if (fileTransferController.hasPendingFiles()
                && !fileTransferController.isSendingFiles()) {

            fileTransferController.sendFiles(
                    connection.getClient(),
                    connection.getSession()
            );

            return;
        }

        sendText();
    }

    private void sendText() {
        if (!connection.isConnected() || messageAreaController.isSendingText()) {
            return;
        }

        Conversation active = conversations.getActiveConversation().orElse(null);
        String text = messageAreaController.getMessageText();

        if (active == null || text.isBlank()) {
            return;
        }

        String peerId = active.getPeerId();

        messageAreaController.setSendingText(true);

        connection.sendText(peerId, text, message -> {
            messageAreaController.setSendingText(false);
            messageAreaController.clearMessage(text);
            addOutgoingMessage(peerId, message);
        }, () -> messageAreaController.setSendingText(false));
    }

    private void openFile(Path file) {
        taskRunner.run(() -> {
            Desktop.getDesktop().open(file.toFile());
            return null;
        }, result -> {}, error ->
                showError("Dosya açılamadı: " + error.getMessage()));
    }

    private void updateControls() {
        boolean connected = connection.isConnected();
        boolean canSend = connected && conversations.getActiveConversation().isPresent();

        connectionPanelController.updateControls(connection.isLocked(), connected);
        conversationListController.updateControls(connected);
        messageAreaController.setCanSend(canSend);

        connectionSwitch.setSelected(connected);
        connectionSwitch.setDisable(connection.isLocked() && !connected);
    }

    private void reset() {
        conversations.clear();

        connectionPanelController.reset();
        conversationListController.reset();
        messageAreaController.reset();
        fileTransferController.reset();

        userAvatar.setText("?");
        userNameLabel.setText("Kullanıcı");
        sessionIdLabel.setText("Bağlantı yok");
        securityLabel.setText("Aktif bağlantı yok");

        status("Bağlı değil", "#969696");
        updateControls();
    }

    private void status(String text, String color) {
        connectionStatusLabel.setText(text);
        connectionStatusLabel.setStyle("-fx-text-fill: " + color + ";");
        connectionStatusIndicator.setStyle("-fx-fill: " + color + ";");
    }

    private void showError(String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR);

        alert.setTitle("SecureChat");
        alert.setHeaderText(null);
        alert.setContentText(message == null ? "Beklenmeyen bir hata oluştu" : message);

        alert.initOwner(settingsOverlay.getScene().getWindow());
        alert.getDialogPane().getStylesheets()
                .addAll(settingsOverlay.getScene().getStylesheets());

        alert.show();
    }

    public void shutdown() {
        connection.shutdown();
        taskRunner.close();
    }
}