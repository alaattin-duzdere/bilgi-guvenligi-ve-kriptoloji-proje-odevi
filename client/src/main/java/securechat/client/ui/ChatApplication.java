package securechat.client.ui;

import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.paint.Color;
import javafx.stage.Screen;
import javafx.stage.Stage;

import securechat.client.ui.component.SecureChatLogo;

import java.util.Objects;

public final class ChatApplication extends Application {

    private ChatController controller;

    @Override
    public void start(Stage stage) throws Exception {

        FXMLLoader loader = new FXMLLoader(
                Objects.requireNonNull(
                        getClass().getResource("/ui/chat.fxml"),
                        "Arayüz dosyası bulunamadı"
                )
        );

        var screen = Screen.getPrimary().getVisualBounds();

        double width = Math.min(1280, screen.getWidth() * 0.92);
        double height = Math.min(900, screen.getHeight() * 0.90);

        Scene scene = new Scene(
                loader.load(),
                width,
                height
        );

        scene.setFill(Color.web("#080808"));

        controller = loader.getController();

        scene.getStylesheets().add(
                Objects.requireNonNull(
                        getClass().getResource("/ui/style.css"),
                        "Stil dosyası bulunamadı"
                ).toExternalForm()
        );

        stage.setTitle("SecureChat");

        stage.getIcons().addAll(
                SecureChatLogo.createIcon(16),
                SecureChatLogo.createIcon(24),
                SecureChatLogo.createIcon(32),
                SecureChatLogo.createIcon(48),
                SecureChatLogo.createIcon(64),
                SecureChatLogo.createIcon(128),
                SecureChatLogo.createIcon(256)
        );

        stage.setMinWidth(900);
        stage.setMinHeight(600);

        stage.setScene(scene);
        stage.centerOnScreen();
        stage.show();
    }

    @Override
    public void stop() {
        if (controller != null) {
            controller.shutdown();
        }
    }
}