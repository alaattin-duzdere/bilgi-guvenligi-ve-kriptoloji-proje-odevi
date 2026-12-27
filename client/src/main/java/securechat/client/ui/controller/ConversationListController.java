package securechat.client.ui.controller;

import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import securechat.client.conversation.Conversation;
import securechat.client.ui.component.ConversationCell;

import java.util.List;
import java.util.function.Consumer;

public final class ConversationListController {

    @FXML private Button newConversationButton;
    @FXML private Button startConversationButton;
    @FXML private TextField receiverIdField;
    @FXML private HBox newConversationPane;
    @FXML private ListView<Conversation> conversationList;

    private Consumer<String> onConversationSelected;
    private Consumer<String> onNewConversation;

    private boolean refreshing;

    @FXML
    private void initialize() {
        newConversationPane.managedProperty()
                .bind(newConversationPane.visibleProperty());

        newConversationButton.setOnAction(e -> toggleConversationPane());
        startConversationButton.setOnAction(e -> newConversation());
        receiverIdField.setOnAction(e -> newConversation());

        conversationList.setCellFactory(list -> new ConversationCell());

        conversationList.getSelectionModel().selectedItemProperty()
                .addListener((observable, oldValue, newValue) -> {
                    if (!refreshing && newValue != null && onConversationSelected != null) {
                        onConversationSelected.accept(newValue.getPeerId());
                    }
                });
    }

    private void toggleConversationPane() {
        boolean visible = !newConversationPane.isVisible();

        newConversationPane.setVisible(visible);

        if (visible) {
            receiverIdField.requestFocus();
        }
    }

    private void newConversation() {
        if (onNewConversation != null) {
            onNewConversation.accept(receiverIdField.getText().strip());
        }
    }

    public void setOnConversationSelected(Consumer<String> action) {
        onConversationSelected = action;
    }

    public void setOnNewConversation(Consumer<String> action) {
        onNewConversation = action;
    }

    public void refresh(List<Conversation> conversations, Conversation active) {
        refreshing = true;

        try {
            if (!conversationList.getItems().equals(conversations)) {
                conversationList.getItems().setAll(conversations);
            }

            if (active != null) {
                conversationList.getSelectionModel().select(active);
            } else {
                conversationList.getSelectionModel().clearSelection();
            }

            conversationList.refresh();
        } finally {
            refreshing = false;
        }
    }

    public void updateControls(boolean connected) {
        newConversationButton.setDisable(!connected);
        receiverIdField.setDisable(!connected);
        startConversationButton.setDisable(!connected);

        if (!connected) {
            newConversationPane.setVisible(false);
        }
    }

    public void clearInput() {
        receiverIdField.clear();
        newConversationPane.setVisible(false);
    }

    public void reset() {
        clearInput();
        conversationList.getItems().clear();
        updateControls(false);
    }
}