package securechat.client.ui.component;

import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import securechat.client.conversation.Conversation;
import securechat.client.conversation.ConversationMessage;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

public final class ConversationCell extends ListCell<Conversation> {

    private static final DateTimeFormatter TIME =
            DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault());

    private final Label avatar = new Label();
    private final Label name = new Label();
    private final Label preview = new Label();
    private final Label time = new Label();
    private final Label unread = new Label();

    private final HBox container;

    public ConversationCell() {
        getStyleClass().add("conversation-cell");

        avatar.getStyleClass().add("avatar");
        name.getStyleClass().add("conversation-name");
        preview.getStyleClass().add("conversation-preview");
        time.getStyleClass().add("conversation-time");
        unread.getStyleClass().add("unread-badge");

        name.setMinWidth(0);
        preview.setMinWidth(0);

        name.setMaxWidth(Double.MAX_VALUE);
        preview.setMaxWidth(Double.MAX_VALUE);

        unread.managedProperty().bind(unread.visibleProperty());

        VBox details = new VBox(4, name, preview);
        details.setAlignment(Pos.CENTER_LEFT);
        details.setMinWidth(0);
        HBox.setHgrow(details, Priority.ALWAYS);

        VBox information = new VBox(6, time, unread);
        information.setAlignment(Pos.CENTER_RIGHT);
        information.setMinWidth(Region.USE_PREF_SIZE);

        container = new HBox(13, avatar, details, information);
        container.setAlignment(Pos.CENTER_LEFT);
        container.prefWidthProperty().bind(widthProperty().subtract(26));
    }

    @Override
    protected void updateItem(Conversation conversation, boolean empty) {
        super.updateItem(conversation, empty);

        if (empty || conversation == null) {
            setGraphic(null);
            return;
        }

        String peerName = conversation.getPeerName();

        name.setText(peerName);

        avatar.setText(peerName.substring(0, peerName.offsetByCodePoints(0, 1))
                .toUpperCase(Locale.forLanguageTag("tr-TR")));

        updatePreview(conversation.getMessages());

        int count = conversation.getUnreadCount();

        unread.setVisible(count > 0);
        unread.setText(count > 99 ? "99+" : String.valueOf(count));

        setGraphic(container);
    }

    private void updatePreview(List<ConversationMessage> messages) {
        if (messages.isEmpty()) {
            preview.setText("Yeni sohbet");
            time.setText("");
            return;
        }

        ConversationMessage last = messages.getLast();

        String content = last.isFile()
                ? last.filePath().getFileName().toString()
                : last.text().replace('\n', ' ');

        preview.setText(content);
        time.setText(TIME.format(Instant.ofEpochMilli(last.timestamp())));
    }
}