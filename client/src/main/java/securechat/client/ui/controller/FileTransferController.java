package securechat.client.ui.controller;

import javafx.animation.PauseTransition;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.util.Duration;

import securechat.client.ChatClient;
import securechat.client.conversation.ConversationMessage;
import securechat.client.session.ClientSession;
import securechat.client.transfer.PendingFileManager;
import securechat.client.ui.util.BackgroundTaskRunner;

import java.io.File;
import java.nio.file.Path;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

public final class FileTransferController {

    @FXML
    private VBox transferProgressPanel;

    @FXML
    private Label transferFileNameLabel,
            transferFileCountLabel,
            transferPercentageLabel;

    @FXML
    private ProgressBar transferProgressBar;

    @FXML
    private HBox pendingFilePanel, pendingFileContainer;

    @FXML
    private Button clearFilesButton;

    private final PendingFileManager pendingFileManager =
            new PendingFileManager();

    private final PauseTransition progressHideDelay =
            new PauseTransition(Duration.seconds(1));

    private BackgroundTaskRunner taskRunner;

    private BiConsumer<String, ConversationMessage> onFileSent;
    private Consumer<String> onError;
    private Consumer<Boolean> onSendingChanged;

    private String activePeerId;
    private boolean sendingFiles;
    private long generation;

    @FXML
    private void initialize() {
        pendingFilePanel.managedProperty()
                .bind(pendingFilePanel.visibleProperty());

        transferProgressPanel.managedProperty()
                .bind(transferProgressPanel.visibleProperty());

        clearFilesButton.setOnAction(e -> clearFiles());

        progressHideDelay.setOnFinished(e ->
                transferProgressPanel.setVisible(false)
        );
    }

    public void configure(
            BackgroundTaskRunner taskRunner,
            BiConsumer<String, ConversationMessage> onFileSent,
            Consumer<String> onError,
            Consumer<Boolean> onSendingChanged
    ) {
        this.taskRunner = taskRunner;
        this.onFileSent = onFileSent;
        this.onError = onError;
        this.onSendingChanged = onSendingChanged;
    }

    public void setActivePeer(String peerId) {
        activePeerId = peerId;
        refreshPendingFiles();
    }

    public boolean isSendingFiles() {
        return sendingFiles;
    }

    public boolean hasPendingFiles() {
        return activePeerId != null &&
                pendingFileManager.hasFiles(activePeerId);
    }

    public void selectFiles() {
        if (activePeerId == null || sendingFiles) {
            return;
        }

        String peerId = activePeerId;
        long id = generation;

        FileChooser chooser = new FileChooser();
        chooser.setTitle("PDF dosyaları seç");

        chooser.getExtensionFilters().add(
                new FileChooser.ExtensionFilter(
                        "PDF dosyaları", "*.pdf", "*.PDF"
                )
        );

        List<File> files = chooser.showOpenMultipleDialog(
                pendingFilePanel.getScene().getWindow()
        );

        if (files == null || files.isEmpty() || id != generation) {
            return;
        }

        try {
            pendingFileManager.addFiles(
                    peerId,
                    files.stream().map(File::toPath).toList()
            );

            refreshPendingFiles();
        } catch (IllegalArgumentException e) {
            onError.accept(e.getMessage());
        }
    }

    public void sendFiles(ChatClient client, ClientSession session) {
        if (sendingFiles || !hasPendingFiles()) {
            return;
        }

        String peerId = activePeerId;
        List<Path> files = pendingFileManager.getFiles(peerId);
        long id = generation;

        setSendingFiles(true);
        progressHideDelay.stop();

        taskRunner.run(() -> {
            for (int i = 0; i < files.size(); i++) {
                Path file = files.get(i);
                int fileIndex = i + 1;

                onUi(id, () ->
                        showTransferProgress(file, fileIndex, files.size())
                );

                client.sendFile(peerId, file, percentage ->
                        onUi(id, () -> updateTransferProgress(percentage))
                );

                ConversationMessage message = new ConversationMessage(
                        session.clientId(),
                        session.displayName(),
                        null,
                        file,
                        System.currentTimeMillis(),
                        true
                );

                onUi(id, () -> {
                    pendingFileManager.removeFile(peerId, file);
                    onFileSent.accept(peerId, message);
                    refreshPendingFiles();
                });
            }

            return null;

        }, result -> {
            if (id != generation) {
                return;
            }

            setSendingFiles(false);
            progressHideDelay.playFromStart();

        }, error -> {
            if (id != generation) {
                return;
            }

            setSendingFiles(false);
            transferProgressPanel.setVisible(false);
            onError.accept("Dosya gönderilemedi: " + error.getMessage());
        });
    }

    private void refreshPendingFiles() {
        pendingFileContainer.getChildren().clear();

        if (activePeerId == null) {
            pendingFilePanel.setVisible(false);
            return;
        }

        String peerId = activePeerId;
        List<Path> files = pendingFileManager.getFiles(peerId);

        pendingFilePanel.setVisible(!files.isEmpty());

        for (Path file : files) {
            Label fileName = new Label(file.getFileName().toString());

            Button removeButton = new Button("×");
            removeButton.getStyleClass().add("pending-remove-button");

            removeButton.setOnAction(e -> {
                pendingFileManager.removeFile(peerId, file);
                refreshPendingFiles();
            });

            HBox fileItem = new HBox(8, fileName, removeButton);
            fileItem.setAlignment(Pos.CENTER_LEFT);
            fileItem.getStyleClass().add("pending-file-item");

            pendingFileContainer.getChildren().add(fileItem);
        }
    }

    private void clearFiles() {
        if (activePeerId != null && !sendingFiles) {
            pendingFileManager.clearFiles(activePeerId);
            refreshPendingFiles();
        }
    }

    private void showTransferProgress(Path file, int index, int total) {
        progressHideDelay.stop();

        transferFileNameLabel.setText(file.getFileName().toString());
        transferFileCountLabel.setText(index + "/" + total);

        updateTransferProgress(0);
        transferProgressPanel.setVisible(true);
    }

    private void updateTransferProgress(int percentage) {
        transferProgressBar.setProgress(percentage / 100.0);
        transferPercentageLabel.setText("%" + percentage);
    }

    private void setSendingFiles(boolean sending) {
        sendingFiles = sending;
        pendingFilePanel.setDisable(sending);
        onSendingChanged.accept(sending);
    }

    private void onUi(long id, Runnable action) {
        taskRunner.runOnUi(() -> {
            if (id == generation) {
                action.run();
            }
        });
    }

    public void reset() {
        ++generation;

        activePeerId = null;
        pendingFileManager.clear();

        progressHideDelay.stop();
        transferProgressPanel.setVisible(false);

        updateTransferProgress(0);
        setSendingFiles(false);
        refreshPendingFiles();
    }
}