package securechat.client.ui.controller;

import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import securechat.client.conversation.Conversation;
import securechat.client.conversation.ConversationMessage;
import securechat.client.ui.component.MessageCell;

import java.nio.file.Path;
import java.util.Locale;
import java.util.function.Consumer;

public final class MessageAreaController {

    @FXML private Label chatAvatar;
    @FXML private Label chatTitleLabel;
    @FXML private Label chatPeerIdLabel;
    @FXML private Label chatSecurityLabel;

    @FXML private ListView<ConversationMessage> messageList;
    @FXML private VBox emptyChatPane;
    @FXML private TextField messageField;

    @FXML private Button sendMessageButton;
    @FXML private Button sendFileButton;

    @FXML private FileTransferController fileTransferController;

    private String activePeerId;

    private boolean canSend;
    private boolean sendingText;
    private boolean sendingFiles;

    public FileTransferController getFileTransferController() {
        return fileTransferController;
    }

    public void setSecurityText(String text) {
        chatSecurityLabel.setText(text);
    }

    public void setOnSend(Runnable action) {
        sendMessageButton.setOnAction(e -> action.run());
    }

    public void setOnSendText(Runnable action) {
        messageField.setOnAction(e -> action.run());
    }

    public void setOnSelectFiles(Runnable action) {
        sendFileButton.setOnAction(e -> action.run());
    }

    public void setOnFileOpen(Consumer<Path> action) {
        messageList.setCellFactory(list -> new MessageCell(action));
    }

    public void showConversation(Conversation conversation) {
        if (conversation == null) {
            clearConversation();
            return;
        }

        String peerName = conversation.getPeerName();

        chatTitleLabel.setText(peerName);
        chatPeerIdLabel.setText(conversation.getPeerId());

        chatAvatar.setText(peerName.substring(0, peerName.offsetByCodePoints(0, 1))
                .toUpperCase(Locale.forLanguageTag("tr-TR")));

        emptyChatPane.setVisible(false);

        if (!conversation.getPeerId().equals(activePeerId)) {
            activePeerId = conversation.getPeerId();
            messageList.getItems().setAll(conversation.getMessages());
            scrollToBottom();
        }
    }

    public void appendMessage(String peerId, ConversationMessage message) {
        if (!peerId.equals(activePeerId)) {
            return;
        }

        messageList.getItems().add(message);
        scrollToBottom();
    }

    public String getMessageText() {
        return messageField.getText();
    }

    public void clearMessage(String sentText) {
        if (sentText.equals(messageField.getText())) {
            messageField.clear();
        }
    }

    public void setSendingText(boolean sendingText) {
        this.sendingText = sendingText;
        updateControls();
    }

    public void setSendingFiles(boolean sendingFiles) {
        this.sendingFiles = sendingFiles;
        updateControls();
    }

    public void setCanSend(boolean canSend) {
        this.canSend = canSend;
        updateControls();
    }

    public boolean isSendingText() {
        return sendingText;
    }

    private void updateControls() {
        messageField.setDisable(!canSend || sendingText);
        sendMessageButton.setDisable(!canSend || sendingText);
        sendFileButton.setDisable(!canSend || sendingFiles);
    }

    private void scrollToBottom() {
        if (!messageList.getItems().isEmpty()) {
            messageList.scrollTo(messageList.getItems().size() - 1);
        }
    }

    private void clearConversation() {
        activePeerId = null;

        messageList.getItems().clear();

        chatAvatar.setText("?");
        chatTitleLabel.setText("Sohbet seçilmedi");
        chatPeerIdLabel.setText("");

        emptyChatPane.setVisible(true);
    }

    public void reset() {
        canSend = false;
        sendingText = false;
        sendingFiles = false;

        messageField.clear();

        setSecurityText("Bağlantı yok");
        clearConversation();
        updateControls();
    }
}