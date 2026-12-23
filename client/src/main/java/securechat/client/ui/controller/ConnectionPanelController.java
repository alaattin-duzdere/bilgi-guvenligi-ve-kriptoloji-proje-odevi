package securechat.client.ui.controller;

import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.TextField;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;

import securechat.crypto.CommunicationMode;
import securechat.crypto.KeyExchangeMethod;

public final class ConnectionPanelController {

    @FXML
    private TextField hostField, portField,
            displayNameField, clientIdField;

    @FXML
    private Button connectButton, disconnectButton,
            copyClientIdButton;

    @FXML
    private ComboBox<CommunicationMode> communicationModeBox;

    @FXML
    private ComboBox<KeyExchangeMethod> keyExchangeBox;

    @FXML
    private ComboBox<String> aesImplementationBox;

    public record ConnectionSettings(
            String host,
            int port,
            String displayName,
            CommunicationMode mode,
            KeyExchangeMethod kexMethod,
            String aesImplementation
    ) {}

    @FXML
    private void initialize() {
        communicationModeBox.getItems().setAll(
                CommunicationMode.values()
        );

        communicationModeBox.setValue(CommunicationMode.SECURE);

        keyExchangeBox.getItems().setAll(
                KeyExchangeMethod.values()
        );

        keyExchangeBox.setValue(KeyExchangeMethod.RSA_2048);

        aesImplementationBox.getItems().setAll("Kütüphanesiz", "Kütüphaneli");

        aesImplementationBox.setValue("Kütüphanesiz");

        communicationModeBox.valueProperty().addListener(
                (observable, oldValue, newValue) ->
                        updateCryptoControls()
        );

        copyClientIdButton.setOnAction(e -> copyClientId());

        updateControls(false, false);
    }

    public void setOnConnect(Runnable action) {
        connectButton.setOnAction(e -> action.run());
    }

    public void setOnDisconnect(Runnable action) {
        disconnectButton.setOnAction(e -> action.run());
    }

    public ConnectionSettings getSettings() {
        String host = hostField.getText().strip();
        String name = displayNameField.getText().strip();

        int port;

        try {
            port = Integer.parseInt(portField.getText().strip());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Port numarası bir tam sayı olmalıdır", e);
        }

        if (host.isBlank() || name.isBlank()) {
            throw new IllegalArgumentException("Sunucu adresi ve kullanıcı adı boş olamaz");
        }

        CommunicationMode mode = communicationModeBox.getValue();

        KeyExchangeMethod kex =
                mode == CommunicationMode.SECURE
                        ? keyExchangeBox.getValue()
                        : null;

        return new ConnectionSettings(
                host,
                port,
                name,
                mode,
                kex,
                aesImplementationBox.getValue()
        );
    }

    public void updateControls(boolean locked, boolean connected) {
        hostField.setDisable(locked);
        portField.setDisable(locked);
        displayNameField.setDisable(locked);
        communicationModeBox.setDisable(locked);

        connectButton.setDisable(locked);
        disconnectButton.setDisable(!connected);
        copyClientIdButton.setDisable(!connected);

        updateCryptoControls();
    }

    private void updateCryptoControls() {
        boolean disabled = communicationModeBox.isDisabled()
                || communicationModeBox.getValue()
                == CommunicationMode.INSECURE;

        keyExchangeBox.setDisable(disabled);
        aesImplementationBox.setDisable(disabled);
    }

    public void setClientId(String clientId) {
        clientIdField.setText(clientId);
    }

    public void reset() {
        clientIdField.clear();
        updateControls(false, false);
    }

    private void copyClientId() {
        ClipboardContent content = new ClipboardContent();
        content.putString(clientIdField.getText());

        Clipboard.getSystemClipboard().setContent(content);
    }
}