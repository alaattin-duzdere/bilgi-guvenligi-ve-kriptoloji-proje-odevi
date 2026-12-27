package securechat.client.ui.component;

import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.shape.SVGPath;

import securechat.client.conversation.ConversationMessage;

import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.function.Consumer;

public final class MessageCell extends ListCell<ConversationMessage> {

    private static final DateTimeFormatter TIME =
            DateTimeFormatter.ofPattern("HH:mm")
                    .withZone(ZoneId.systemDefault());

    private final Label body = new Label();
    private final Label time = new Label();

    private final Button fileButton = new Button();

    private final SVGPath fileIcon = new SVGPath();
    private final Region fileDivider = new Region();

    private final HBox bubble = new HBox(22);
    private final HBox row = new HBox(bubble);

    public MessageCell(Consumer<Path> onFileOpen) {

        getStyleClass().add("message-cell");

        setText(null);

        body.setWrapText(true);
        body.setMinWidth(0);
        body.setMaxWidth(430);
        body.getStyleClass().add("message-body");

        time.getStyleClass().add("message-time");
        time.setMinWidth(Region.USE_PREF_SIZE);

        fileButton.setWrapText(true);
        fileButton.setMaxWidth(310);
        fileButton.getStyleClass().add("file-link");

        fileIcon.setContent(
                "M3 2 H17 L27 12 V34 H3 Z M17 2 V12 H27"
        );

        fileIcon.getStyleClass().add("pdf-icon");

        fileDivider.getStyleClass().add("file-divider");

        bubble.getStyleClass().add("message-bubble");
        bubble.setAlignment(Pos.BOTTOM_LEFT);
        bubble.setMaxWidth(Region.USE_PREF_SIZE);

        row.prefWidthProperty().bind(
                widthProperty().subtract(12)
        );

        row.setMinWidth(0);

        fileButton.setOnAction(event -> {
            ConversationMessage message = getItem();

            if (message != null && message.isFile()) {
                onFileOpen.accept(message.filePath());
            }
        });
    }

    @Override
    protected void updateItem(
            ConversationMessage message,
            boolean empty
    ) {
        super.updateItem(message, empty);

        if (empty || message == null) {
            setText(null);
            setGraphic(null);
            return;
        }

        boolean outgoing = message.outgoing();

        bubble.getStyleClass().removeAll(
                "incoming-bubble",
                "outgoing-bubble",
                "file-bubble"
        );

        bubble.getStyleClass().add(
                outgoing
                        ? "outgoing-bubble"
                        : "incoming-bubble"
        );

        row.setAlignment(
                outgoing
                        ? Pos.CENTER_RIGHT
                        : Pos.CENTER_LEFT
        );

        time.setText(
                TIME.format(
                        Instant.ofEpochMilli(message.timestamp())
                )
        );

        if (message.isFile()) {

            bubble.getStyleClass().add("file-bubble");

            fileButton.setText(
                    message.filePath().getFileName().toString()
            );

            HBox fileContent = new HBox(
                    18,
                    fileIcon,
                    fileDivider,
                    fileButton
            );

            fileContent.setAlignment(Pos.CENTER_LEFT);

            bubble.getChildren().setAll(
                    fileContent,
                    time
            );

        } else {

            body.setText(message.text());

            bubble.getChildren().setAll(
                    body,
                    time
            );
        }

        setGraphic(row);
    }
}